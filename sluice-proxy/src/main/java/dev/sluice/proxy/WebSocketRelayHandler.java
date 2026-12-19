package dev.sluice.proxy;

import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.WebSocketFrame;
import dev.sluice.core.proxy.WebSocketGate;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.ContinuationWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PongWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

/** Relays WebSocket frames between client and upstream, passing each through the gate and sink. */
final class WebSocketRelayHandler extends SimpleChannelInboundHandler<io.netty.handler.codec.http.websocketx.WebSocketFrame> {
    private final Channel peer;
    private final WebSocketFrame.Direction direction;
    private final ProxyServer server;
    private final String url;
    private final MessageMetadata baseMeta;

    WebSocketRelayHandler(Channel peer, WebSocketFrame.Direction direction,
                          ProxyServer server, String url, MessageMetadata baseMeta) {
        this.peer = peer;
        this.direction = direction;
        this.server = server;
        this.url = url;
        this.baseMeta = baseMeta;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, io.netty.handler.codec.http.websocketx.WebSocketFrame nettyFrame) {
        WebSocketFrame model = toModel(nettyFrame, direction);
        server.wsGate.frame(model).whenComplete((dec, err) -> {
            if (err != null || dec instanceof WebSocketGate.Drop) {
                return;
            }
            WebSocketFrame forwarded = ((WebSocketGate.Forward) dec).frame();
            server.sink.webSocketFrame(forwarded, url, baseMeta);
            io.netty.handler.codec.http.websocketx.WebSocketFrame out = fromModel(forwarded);
            if (peer.isActive()) {
                peer.writeAndFlush(out);
            } else {
                out.release();
            }
        });
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        server.sink.webSocketClosed(url, baseMeta);
        if (peer.isActive()) peer.close();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ctx.close();
    }

    static WebSocketFrame toModel(io.netty.handler.codec.http.websocketx.WebSocketFrame f, WebSocketFrame.Direction dir) {
        byte[] payload = ByteBufUtil.getBytes(f.content());
        WebSocketFrame.Opcode opcode;
        boolean fin = f.isFinalFragment();
        if (f instanceof TextWebSocketFrame) opcode = WebSocketFrame.Opcode.TEXT;
        else if (f instanceof BinaryWebSocketFrame) opcode = WebSocketFrame.Opcode.BINARY;
        else if (f instanceof CloseWebSocketFrame) opcode = WebSocketFrame.Opcode.CLOSE;
        else if (f instanceof PingWebSocketFrame) opcode = WebSocketFrame.Opcode.PING;
        else if (f instanceof PongWebSocketFrame) opcode = WebSocketFrame.Opcode.PONG;
        else if (f instanceof ContinuationWebSocketFrame) opcode = WebSocketFrame.Opcode.CONTINUATION;
        else opcode = WebSocketFrame.Opcode.BINARY;
        return new WebSocketFrame(dir, opcode, fin, payload);
    }

    static io.netty.handler.codec.http.websocketx.WebSocketFrame fromModel(WebSocketFrame f) {
        var buf = Unpooled.wrappedBuffer(f.payloadUnsafe());
        return switch (f.opcode()) {
            case TEXT -> new TextWebSocketFrame(f.fin(), 0, buf);
            case BINARY -> new BinaryWebSocketFrame(f.fin(), 0, buf);
            case CLOSE -> new CloseWebSocketFrame(f.fin(), 0, buf);
            case PING -> new PingWebSocketFrame(f.fin(), 0, buf);
            case PONG -> new PongWebSocketFrame(f.fin(), 0, buf);
            case CONTINUATION -> new ContinuationWebSocketFrame(f.fin(), 0, buf);
        };
    }
}
