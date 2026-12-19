package dev.sluice.proxy;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.ssl.SslHandler;

/** Looks at the first bytes inside a CONNECT tunnel: TLS gets intercepted, anything else is treated as plain HTTP. */
final class TunnelSniffer extends ChannelInboundHandlerAdapter {
    private final ProxyServer server;
    private final FrontendHandler frontend;
    private final String host;

    TunnelSniffer(ProxyServer server, FrontendHandler frontend, String host) {
        this.server = server;
        this.frontend = frontend;
        this.host = host;
    }

    @Override public void channelRead(ChannelHandlerContext ctx, Object msg) {
        boolean tls = msg instanceof ByteBuf b && SslHandler.isEncrypted(b, false);
        frontend.tunnelIsTls(tls);
        if (tls) ctx.pipeline().addAfter(ctx.name(), "tls", new SslHandler(server.serverContextFor(host).newEngine(ctx.alloc())));
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(msg);
    }
}
