package dev.sluice.proxy;

import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import dev.sluice.core.proxy.InterceptGate;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.ssl.SslHandler;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Client-facing side: CONNECT (TLS interception), absolute-form and origin-form (invisible) requests. */
final class FrontendHandler extends SimpleChannelInboundHandler<FullHttpRequest> {
    private final ProxyServer server;
    private String tunnelHost;
    private int tunnelPort;
    private boolean tls;

    FrontendHandler(ProxyServer server) { this.server = server; }

    @Override protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest nreq) {
        if (nreq.method() == HttpMethod.CONNECT) { connect(ctx, nreq.uri()); return; }
        boolean keepAlive = HttpUtil.isKeepAlive(nreq);
        HttpRequest model = toModel(nreq);

        String host; int port; boolean useTls;
        if (model.target().contains("://")) {
            Target t = Target.parse(model.target(), null, false);
            host = t.host(); port = t.port(); useTls = t.scheme().equals("https");
        } else if (tunnelHost != null) {
            host = tunnelHost; port = tunnelPort; useTls = tls;
        } else {
            Optional<String> hh = model.headers().first("Host");
            if (hh.isEmpty()) { respond(ctx, simple(400, "Bad Request", "Missing Host"), false); return; }
            Target t = Target.parse(model.target(), hh.get(), false);
            host = t.host(); port = t.port(); useTls = false;
        }

        if (isWebSocketUpgrade(model)) {
            WebSocketUpgradeHandler.upgrade(ctx, server, model, host, port, useTls);
            return;
        }

        exchange(ctx, model, host, port, useTls, keepAlive);
    }

    private static boolean isWebSocketUpgrade(HttpRequest req) {
        return req.headers().first("Upgrade")
                .map(v -> v.equalsIgnoreCase("websocket")).orElse(false);
    }

    private void exchange(ChannelHandlerContext ctx, HttpRequest original, String host, int port, boolean useTls, boolean keepAlive) {
        HttpRequest rewritten = server.rewriter.rewriteRequest(original);
        String remote = host + ":" + port;
        var loop = ctx.channel().eventLoop();
        server.gate.request(rewritten).thenCompose(dec -> {
            if (dec instanceof InterceptGate.Drop) return CompletableFuture.<Object[]>failedFuture(new Dropped());
            HttpRequest toSend = ((InterceptGate.Forward<HttpRequest>) dec).message();
            return server.upstream.send(loop, host, port, useTls, toSend, server.routing).thenCompose(res -> {
                HttpResponse rw = server.rewriter.rewriteResponse(res.response());
                return server.gate.response(toSend, rw).thenApply(rd -> new Object[] {toSend, res, rd});
            });
        }).whenComplete((out, err) -> loop.execute(() -> {
            if (err != null) {
                Throwable cause = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                server.sink.completed(rewritten, Optional.empty(), meta(remote, Optional.empty()));
                if (cause instanceof Dropped) { ctx.close(); return; }
                respond(ctx, simple(502, "Bad Gateway", "Upstream error: " + cause), false);
                return;
            }
            HttpRequest sent = (HttpRequest) out[0];
            UpstreamClient.Result res = (UpstreamClient.Result) out[1];
            @SuppressWarnings("unchecked") var dec = (InterceptGate.Decision<HttpResponse>) out[2];
            if (dec instanceof InterceptGate.Drop) {
                server.sink.completed(sent, Optional.empty(), meta(remote, res.tls()));
                ctx.close();
                return;
            }
            HttpResponse finalResp = ((InterceptGate.Forward<HttpResponse>) dec).message();
            server.sink.completed(sent, Optional.of(finalResp), meta(remote, res.tls()));
            respond(ctx, fromModel(finalResp), keepAlive);
        }));
    }

    private void connect(ChannelHandlerContext ctx, String authority) {
        Target t = Target.parse("/", authority, true);
        boolean passThrough = server.routing.passThrough(t.host(), t.port());
        FullHttpResponse ok = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1,
            new HttpResponseStatus(200, "Connection Established"));
        ctx.writeAndFlush(ok).addListener(f -> {
            if (!f.isSuccess()) { ctx.close(); return; }
            tunnelHost = t.host(); tunnelPort = t.port();
            if (passThrough) { relay(ctx, t.host(), t.port()); return; }
            ctx.pipeline().addFirst("sniff", new TunnelSniffer(server, this, t.host(), t.port()));
        });
    }

    void tunnelIsTls(boolean isTls) { this.tls = isTls; }

    /** Blind byte relay for pass-through hosts: no interception, no content logging. */
    private void relay(ChannelHandlerContext ctx, String host, int port) {
        ctx.pipeline().remove("codec");
        ctx.pipeline().remove("agg");
        ctx.channel().config().setAutoRead(false);
        io.netty.channel.Channel client = ctx.channel();
        io.netty.bootstrap.Bootstrap b = new io.netty.bootstrap.Bootstrap().group(client.eventLoop())
            .channel(io.netty.channel.socket.nio.NioSocketChannel.class);
        dev.sluice.core.proxy.Routing.Route route = server.routing.route(host, port);
        String connectHost = server.routing.mapHost(host).orElse(host);
        if (route.kind() != dev.sluice.core.proxy.Routing.Kind.DIRECT) b.resolver(io.netty.resolver.NoopAddressResolverGroup.INSTANCE);
        b.handler(new io.netty.channel.ChannelInitializer<io.netty.channel.socket.SocketChannel>() {
            @Override protected void initChannel(io.netty.channel.socket.SocketChannel ch) {
                UpstreamClient.addRouteHandler(ch.pipeline(), route);
                ch.pipeline().addLast(new RelayHandler(client));
            }
        });
        b.connect(route.kind() == dev.sluice.core.proxy.Routing.Kind.DIRECT
            ? new java.net.InetSocketAddress(connectHost, port) : java.net.InetSocketAddress.createUnresolved(connectHost, port))
            .addListener(f -> {
                if (!f.isSuccess()) { client.close(); return; }
                io.netty.channel.Channel up = ((io.netty.channel.ChannelFuture) f).channel();
                client.pipeline().replace("proxy", "relay", new RelayHandler(up));
                client.config().setAutoRead(true);
            });
    }

    private static MessageMetadata meta(String remote, Optional<MessageMetadata.TlsInfo> tls) {
        return new MessageMetadata(MessageMetadata.Tool.PROXY, Instant.now(), remote, tls);
    }

    private static void respond(ChannelHandlerContext ctx, FullHttpResponse r, boolean keepAlive) {
        r.headers().set("Content-Length", r.content().readableBytes());
        if (keepAlive) {
            ctx.writeAndFlush(r);
        } else {
            ctx.writeAndFlush(r).addListener(ChannelFutureListener.CLOSE);
        }
    }

    private static FullHttpResponse simple(int code, String reason, String text) {
        FullHttpResponse r = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, new HttpResponseStatus(code, reason),
            Unpooled.wrappedBuffer(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        r.headers().set("Content-Type", "text/plain; charset=utf-8");
        return r;
    }

    private static HttpRequest toModel(FullHttpRequest r) {
        List<HttpHeaders.Header> hs = new ArrayList<>();
        for (Map.Entry<String, String> e : r.headers().entries()) hs.add(new HttpHeaders.Header(e.getKey(), e.getValue()));
        return new HttpRequest(r.method().name(), r.uri(),
            r.protocolVersion().equals(HttpVersion.HTTP_1_0) ? Protocol.HTTP_1_0 : Protocol.HTTP_1_1,
            new HttpHeaders(hs), ByteBufUtil.getBytes(r.content()), false);
    }

    private static FullHttpResponse fromModel(HttpResponse m) {
        FullHttpResponse r = new DefaultFullHttpResponse(
            m.protocol() == Protocol.HTTP_1_0 ? HttpVersion.HTTP_1_0 : HttpVersion.HTTP_1_1,
            new HttpResponseStatus(m.status(), m.reason()), Unpooled.wrappedBuffer(m.bodyUnsafe()));
        for (HttpHeaders.Header h : m.headers().entries()) {
            // Framing is re-derived from the buffered body; the original transfer coding does not survive.
            if (h.name().equalsIgnoreCase("transfer-encoding") || h.name().equalsIgnoreCase("content-length")
                || h.name().equalsIgnoreCase("connection")) continue;
            r.headers().add(h.name(), h.value());
        }
        return r;
    }

    @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) { ctx.close(); }

    private static final class Dropped extends RuntimeException {
        Dropped() { super("dropped by user", null, false, false); }
    }
}
