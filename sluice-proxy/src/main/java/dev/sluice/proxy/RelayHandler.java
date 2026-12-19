package dev.sluice.proxy;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

/** Copies bytes to the peer channel and closes both sides together. */
final class RelayHandler extends ChannelInboundHandlerAdapter {
    private final Channel peer;

    RelayHandler(Channel peer) { this.peer = peer; }

    @Override public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (peer.isActive()) peer.writeAndFlush(msg); else io.netty.util.ReferenceCountUtil.release(msg);
    }

    @Override public void channelInactive(ChannelHandlerContext ctx) { peer.close(); }

    @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) { ctx.close(); peer.close(); }
}
