package dev.sluice.proxy;

import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import dev.sluice.core.msg.WebSocketFrame;
import dev.sluice.core.proxy.Routing;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.websocketx.WebSocket13FrameDecoder;
import io.netty.handler.codec.http.websocketx.WebSocket13FrameEncoder;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslHandler;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import io.netty.resolver.NoopAddressResolverGroup;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLParameters;

/**
 * Handles the WebSocket upgrade: sends the upgrade request upstream, and on 101
 * swaps both pipelines to WebSocket frame relay mode.
 */
final class WebSocketUpgradeHandler {

    static void upgrade(ChannelHandlerContext clientCtx, ProxyServer server,
                        HttpRequest model, String host, int port, boolean useTls) {
        Target t = Target.parse(model.target(), host + ":" + port, useTls);
        String wsUrl = (useTls ? "wss" : "ws") + "://" + host + ":" + port + t.path()
                + (t.query().isEmpty() ? "" : "?" + t.query());

        FullHttpRequest out = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1,
                HttpMethod.valueOf(model.method()),
                t.path() + (t.query().isEmpty() ? "" : "?" + t.query()),
                Unpooled.wrappedBuffer(model.bodyUnsafe()));
        for (HttpHeaders.Header h : model.headers().entries()) {
            if (h.name().equalsIgnoreCase("proxy-connection") || h.name().equalsIgnoreCase("proxy-authorization"))
                continue;
            // Strip Sec-WebSocket-Extensions to prevent double compression.
            if (h.name().equalsIgnoreCase("sec-websocket-extensions")) continue;
            out.headers().add(h.name(), h.value());
        }

        Routing.Route route = server.routing.route(host, port);
        String connectHost = server.routing.mapHost(host).orElse(host);

        Bootstrap bootstrap = new Bootstrap()
                .group(clientCtx.channel().eventLoop())
                .channel(NioSocketChannel.class);
        if (route.kind() != Routing.Kind.DIRECT)
            bootstrap.resolver(NoopAddressResolverGroup.INSTANCE);

        CompletableFuture<UpgradeResult> done = new CompletableFuture<>();
        bootstrap.handler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) throws Exception {
                UpstreamClient.addRouteHandler(ch.pipeline(), route);
                if (useTls) {
                    SslContextBuilder b = SslContextBuilder.forClient();
                    if (!server.upstream.verify) b.trustManager(InsecureTrustManagerFactory.INSTANCE);
                    SslContext ctx = b.build();
                    SSLEngine engine = ctx.newEngine(ch.alloc(), host, port);
                    if (server.upstream.verify) {
                        SSLParameters p = engine.getSSLParameters();
                        p.setEndpointIdentificationAlgorithm("HTTPS");
                        engine.setSSLParameters(p);
                    }
                    ch.pipeline().addLast("tls", new SslHandler(engine));
                }
                ch.pipeline().addLast(new HttpClientCodec())
                        .addLast(new HttpObjectAggregator(ProxyServer.MAX_BODY))
                        .addLast(new SimpleChannelInboundHandler<FullHttpResponse>() {
                            @Override
                            protected void channelRead0(ChannelHandlerContext ctx, FullHttpResponse resp) {
                                Optional<MessageMetadata.TlsInfo> tlsInfo = Optional.empty();
                                SslHandler sh = ctx.pipeline().get(SslHandler.class);
                                if (sh != null) {
                                    var s = sh.engine().getSession();
                                    tlsInfo = Optional.of(new MessageMetadata.TlsInfo(
                                            s.getProtocol(), s.getCipherSuite(), host));
                                }
                                resp.retain();
                                done.complete(new UpgradeResult(ctx.channel(), resp, tlsInfo));
                            }

                            @Override
                            public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                                done.completeExceptionally(cause);
                                ctx.close();
                            }

                            @Override
                            public void channelInactive(ChannelHandlerContext ctx) {
                                done.completeExceptionally(new java.io.IOException("upstream closed before upgrade response"));
                            }
                        });
            }
        });

        InetSocketAddress addr = route.kind() == Routing.Kind.DIRECT
                ? new InetSocketAddress(connectHost, port)
                : InetSocketAddress.createUnresolved(connectHost, port);

        bootstrap.connect(addr).addListener((ChannelFuture f) -> {
            if (!f.isSuccess()) {
                done.completeExceptionally(f.cause());
                return;
            }
            Channel upstream = f.channel();
            upstream.writeAndFlush(out).addListener(w -> {
                if (!w.isSuccess()) {
                    done.completeExceptionally(w.cause());
                    upstream.close();
                }
            });
        });

        done.whenComplete((result, err) -> clientCtx.channel().eventLoop().execute(() -> {
            if (err != null) {
                sendError(clientCtx, 502, "WebSocket upgrade failed: " + err.getMessage());
                return;
            }
            try {
                if (result.response.status().code() != 101) {
                    // Not an upgrade — forward the response as-is and close.
                    var resp = UpstreamClient.toModel(result.response);
                    server.sink.completed(model, Optional.of(resp),
                            new MessageMetadata(MessageMetadata.Tool.PROXY, Instant.now(),
                                    host + ":" + port, result.tlsInfo));
                    sendHttpResponse(clientCtx, result.response);
                    result.upstreamChannel.close();
                    return;
                }

                // 101 — install WebSocket relay on both sides.
                MessageMetadata baseMeta = new MessageMetadata(MessageMetadata.Tool.PROXY,
                        Instant.now(), host + ":" + port, result.tlsInfo);
                // Log the upgrade exchange.
                server.sink.completed(model, Optional.of(UpstreamClient.toModel(result.response)), baseMeta);

                // Forward the 101 to the client.
                sendHttpResponse(clientCtx, result.response);

                Channel clientCh = clientCtx.channel();
                Channel upstreamCh = result.upstreamChannel;

                // Client side: replace HTTP codec with WebSocket server-side codec.
                clientCh.pipeline().remove("codec");
                clientCh.pipeline().remove("agg");
                clientCh.pipeline().remove("proxy");
                // Server-side decoder: client frames are masked. Encoder: server frames are unmasked.
                clientCh.pipeline().addLast("ws-decoder", new WebSocket13FrameDecoder(true, false, 65536, false));
                clientCh.pipeline().addLast("ws-encoder", new WebSocket13FrameEncoder(false));
                clientCh.pipeline().addLast("ws-relay", new WebSocketRelayHandler(
                        upstreamCh, WebSocketFrame.Direction.CLIENT_TO_SERVER,
                        server, wsUrl, baseMeta));

                // Upstream side: replace HTTP codec with WebSocket client-side codec.
                upstreamCh.pipeline().remove(HttpClientCodec.class);
                upstreamCh.pipeline().remove(HttpObjectAggregator.class);
                // Remove the response handler used for the upgrade.
                var last = upstreamCh.pipeline().last();
                if (last != null) upstreamCh.pipeline().remove(last);
                // Client-side decoder: server frames are unmasked. Encoder: client frames are masked.
                upstreamCh.pipeline().addLast("ws-decoder", new WebSocket13FrameDecoder(false, false, 65536, false));
                upstreamCh.pipeline().addLast("ws-encoder", new WebSocket13FrameEncoder(true));
                upstreamCh.pipeline().addLast("ws-relay", new WebSocketRelayHandler(
                        clientCh, WebSocketFrame.Direction.SERVER_TO_CLIENT,
                        server, wsUrl, baseMeta));
            } finally {
                result.response.release();
            }
        }));
    }

    private static void sendHttpResponse(ChannelHandlerContext ctx, FullHttpResponse resp) {
        resp.retain();
        ctx.writeAndFlush(resp);
    }

    private static void sendError(ChannelHandlerContext ctx, int code, String msg) {
        var r = new io.netty.handler.codec.http.DefaultFullHttpResponse(HttpVersion.HTTP_1_1,
                new HttpResponseStatus(code, "Bad Gateway"),
                Unpooled.wrappedBuffer(msg.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        r.headers().set("Content-Type", "text/plain; charset=utf-8");
        r.headers().set("Content-Length", r.content().readableBytes());
        ctx.writeAndFlush(r).addListener(io.netty.channel.ChannelFutureListener.CLOSE);
    }

    private record UpgradeResult(Channel upstreamChannel, FullHttpResponse response,
                                  Optional<MessageMetadata.TlsInfo> tlsInfo) { }
}
