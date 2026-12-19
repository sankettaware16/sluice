package dev.sluice.proxy;

import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.proxy.InterceptGate;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http2.DefaultHttp2DataFrame;
import io.netty.handler.codec.http2.DefaultHttp2Headers;
import io.netty.handler.codec.http2.DefaultHttp2HeadersFrame;
import io.netty.handler.codec.http2.Http2DataFrame;
import io.netty.handler.codec.http2.Http2Headers;
import io.netty.handler.codec.http2.Http2HeadersFrame;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Handles individual HTTP/2 streams from the browser. Converts h2 pseudo-headers + data
 * into the HTTP/1.1 model, runs the exchange through the same intercept/rewrite/upstream
 * path, and sends the response back as h2 frames.
 */
final class Http2FrontendHandler extends SimpleChannelInboundHandler<io.netty.handler.codec.http2.Http2Frame> {
    private final ProxyServer server;
    private final String tunnelHost;
    private final int tunnelPort;

    private String method;
    private String path;
    private String authority;
    private String scheme;
    private List<HttpHeaders.Header> headers = new ArrayList<>();
    private ByteArrayOutputStream body = new ByteArrayOutputStream();
    private boolean headersReceived;

    Http2FrontendHandler(ProxyServer server, String tunnelHost, int tunnelPort) {
        this.server = server;
        this.tunnelHost = tunnelHost;
        this.tunnelPort = tunnelPort;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, io.netty.handler.codec.http2.Http2Frame frame) {
        if (frame instanceof Http2HeadersFrame hf) {
            Http2Headers h2h = hf.headers();
            method = h2h.method() != null ? h2h.method().toString() : "GET";
            path = h2h.path() != null ? h2h.path().toString() : "/";
            authority = h2h.authority() != null ? h2h.authority().toString() : tunnelHost + ":" + tunnelPort;
            scheme = h2h.scheme() != null ? h2h.scheme().toString() : "https";
            h2h.forEach(e -> {
                String name = e.getKey().toString();
                if (!name.startsWith(":")) {
                    headers.add(new HttpHeaders.Header(name, e.getValue().toString()));
                }
            });
            if (!headers.stream().anyMatch(h -> h.name().equalsIgnoreCase("host"))) {
                headers.add(0, new HttpHeaders.Header("Host", authority));
            }
            headersReceived = true;
            if (hf.isEndStream()) {
                dispatch(ctx);
            }
        } else if (frame instanceof Http2DataFrame df) {
            if (df.content().readableBytes() > 0) {
                byte[] chunk = ByteBufUtil.getBytes(df.content());
                body.write(chunk, 0, chunk.length);
            }
            if (df.isEndStream()) {
                dispatch(ctx);
            }
        }
    }

    private void dispatch(ChannelHandlerContext ctx) {
        if (!headersReceived) return;
        HttpRequest model = new HttpRequest(method, path, Protocol.HTTP_2,
                new HttpHeaders(headers), body.toByteArray(), false);

        String host = tunnelHost;
        int port = tunnelPort;
        boolean useTls = scheme.equals("https");
        String remote = host + ":" + port;

        HttpRequest rewritten = server.rewriter.rewriteRequest(model);
        var loop = ctx.channel().eventLoop();
        server.gate.request(rewritten).thenCompose(dec -> {
            if (dec instanceof InterceptGate.Drop) return CompletableFuture.<Object[]>failedFuture(new Dropped());
            HttpRequest toSend = ((InterceptGate.Forward<HttpRequest>) dec).message();
            return server.upstream.send(loop, host, port, useTls, toSend, server.routing).thenCompose(res -> {
                HttpResponse rw = server.rewriter.rewriteResponse(res.response());
                return server.gate.response(toSend, rw).thenApply(rd -> new Object[]{toSend, res, rd});
            });
        }).whenComplete((out, err) -> loop.execute(() -> {
            if (err != null) {
                Throwable cause = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                server.sink.completed(rewritten, Optional.empty(), meta(remote, Optional.empty()));
                if (cause instanceof Dropped) {
                    ctx.writeAndFlush(resetFrame()).addListener(ChannelFutureListener.CLOSE);
                    return;
                }
                sendH2Response(ctx, 502, "Bad Gateway", ("Upstream error: " + cause).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                return;
            }
            HttpRequest sent = (HttpRequest) out[0];
            UpstreamClient.Result res = (UpstreamClient.Result) out[1];
            @SuppressWarnings("unchecked") var dec = (InterceptGate.Decision<HttpResponse>) out[2];
            if (dec instanceof InterceptGate.Drop) {
                server.sink.completed(sent, Optional.empty(), meta(remote, res.tls()));
                ctx.writeAndFlush(resetFrame()).addListener(ChannelFutureListener.CLOSE);
                return;
            }
            HttpResponse finalResp = ((InterceptGate.Forward<HttpResponse>) dec).message();
            server.sink.completed(sent, Optional.of(finalResp), meta(remote, res.tls()));
            sendH2Response(ctx, finalResp);
        }));
    }

    private void sendH2Response(ChannelHandlerContext ctx, HttpResponse resp) {
        Http2Headers h2h = new DefaultHttp2Headers().status(String.valueOf(resp.status()));
        for (HttpHeaders.Header h : resp.headers().entries()) {
            String n = h.name().toLowerCase();
            if (n.equals("transfer-encoding") || n.equals("connection") || n.equals("keep-alive")) continue;
            h2h.add(n, h.value());
        }
        byte[] bodyBytes = resp.bodyUnsafe();
        if (bodyBytes.length == 0) {
            ctx.writeAndFlush(new DefaultHttp2HeadersFrame(h2h, true));
        } else {
            ctx.write(new DefaultHttp2HeadersFrame(h2h, false));
            ctx.writeAndFlush(new DefaultHttp2DataFrame(Unpooled.wrappedBuffer(bodyBytes), true));
        }
    }

    private void sendH2Response(ChannelHandlerContext ctx, int status, String reason, byte[] body) {
        Http2Headers h2h = new DefaultHttp2Headers().status(String.valueOf(status));
        h2h.add("content-type", "text/plain; charset=utf-8");
        if (body.length == 0) {
            ctx.writeAndFlush(new DefaultHttp2HeadersFrame(h2h, true));
        } else {
            ctx.write(new DefaultHttp2HeadersFrame(h2h, false));
            ctx.writeAndFlush(new DefaultHttp2DataFrame(Unpooled.wrappedBuffer(body), true));
        }
    }

    private static io.netty.handler.codec.http2.DefaultHttp2ResetFrame resetFrame() {
        return new io.netty.handler.codec.http2.DefaultHttp2ResetFrame(io.netty.handler.codec.http2.Http2Error.CANCEL);
    }

    private static MessageMetadata meta(String remote, Optional<MessageMetadata.TlsInfo> tls) {
        return new MessageMetadata(MessageMetadata.Tool.PROXY, Instant.now(), remote, tls);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) { ctx.close(); }

    private static final class Dropped extends RuntimeException {
        Dropped() { super("dropped by user", null, false, false); }
    }
}
