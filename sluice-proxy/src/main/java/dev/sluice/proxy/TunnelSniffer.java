package dev.sluice.proxy;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http2.Http2FrameCodecBuilder;
import io.netty.handler.codec.http2.Http2MultiplexHandler;
import io.netty.handler.ssl.ApplicationProtocolNames;
import io.netty.handler.ssl.ApplicationProtocolNegotiationHandler;
import io.netty.handler.ssl.SslHandler;

/** Looks at the first bytes inside a CONNECT tunnel: TLS gets intercepted (with ALPN h2/h1.1), anything else is treated as plain HTTP. */
final class TunnelSniffer extends ChannelInboundHandlerAdapter {
    private final ProxyServer server;
    private final FrontendHandler frontend;
    private final String host;
    private final int port;

    TunnelSniffer(ProxyServer server, FrontendHandler frontend, String host, int port) {
        this.server = server;
        this.frontend = frontend;
        this.host = host;
        this.port = port;
    }

    @Override public void channelRead(ChannelHandlerContext ctx, Object msg) {
        boolean tls = msg instanceof ByteBuf b && SslHandler.isEncrypted(b, false);
        frontend.tunnelIsTls(tls);
        if (tls) {
            SslHandler sslHandler = new SslHandler(server.serverContextFor(host).newEngine(ctx.alloc()));
            ctx.pipeline().addAfter(ctx.name(), "tls", sslHandler);
            ctx.pipeline().addAfter("tls", "alpn", new AlpnHandler(server, host, port));
        }
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(msg);
    }

    private static final class AlpnHandler extends ApplicationProtocolNegotiationHandler {
        private final ProxyServer server;
        private final String host;
        private final int port;

        AlpnHandler(ProxyServer server, String host, int port) {
            super(ApplicationProtocolNames.HTTP_1_1);
            this.server = server;
            this.host = host;
            this.port = port;
        }

        @Override
        protected void configurePipeline(ChannelHandlerContext ctx, String protocol) {
            if (ApplicationProtocolNames.HTTP_2.equals(protocol)) {
                // Remove HTTP/1.1 handlers and install HTTP/2 stack.
                ctx.pipeline().remove("codec");
                ctx.pipeline().remove("agg");
                ctx.pipeline().remove("proxy");
                ctx.pipeline().addLast(Http2FrameCodecBuilder.forServer().build());
                ctx.pipeline().addLast(new Http2MultiplexHandler(
                    new io.netty.channel.ChannelInitializer<io.netty.channel.Channel>() {
                        @Override protected void initChannel(io.netty.channel.Channel ch) {
                            ch.pipeline().addLast(new Http2FrontendHandler(server, host, port));
                        }
                    }));
            }
            // HTTP/1.1: existing codec/agg/proxy handlers are already in the pipeline.
        }
    }
}
