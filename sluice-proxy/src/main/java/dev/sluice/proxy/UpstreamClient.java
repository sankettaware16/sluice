package dev.sluice.proxy;

import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoop;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslHandler;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import io.netty.handler.proxy.HttpProxyHandler;
import io.netty.handler.proxy.Socks5ProxyHandler;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.resolver.NoopAddressResolverGroup;
import dev.sluice.core.proxy.Routing;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLParameters;

/** One connection per exchange to the origin; closed after the response (no pooling yet). */
public final class UpstreamClient {
    public record Result(HttpResponse response, Optional<MessageMetadata.TlsInfo> tls) { }

    private final SslContext tls;
    final boolean verify;

    UpstreamClient(boolean verify) {
        this.verify = verify;
        try {
            SslContextBuilder b = SslContextBuilder.forClient();
            if (!verify) b.trustManager(InsecureTrustManagerFactory.INSTANCE);
            this.tls = b.build();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    CompletableFuture<Result> send(EventLoop loop, String host, int port, boolean useTls, HttpRequest req) {
        return send(loop, host, port, useTls, req, Routing.DEFAULT);
    }

    CompletableFuture<Result> send(EventLoop loop, String host, int port, boolean useTls, HttpRequest req, Routing routing) {
        CompletableFuture<Result> done = new CompletableFuture<>();
        Target t = Target.parse(req.target(), host + ":" + port, useTls);
        FullHttpRequest out = new DefaultFullHttpRequest(
            req.protocol() == Protocol.HTTP_1_0 ? HttpVersion.HTTP_1_0 : HttpVersion.HTTP_1_1,
            HttpMethod.valueOf(req.method()), t.path() + (t.query().isEmpty() ? "" : "?" + t.query()),
            Unpooled.wrappedBuffer(req.bodyUnsafe()));
        boolean sawLength = false;
        for (HttpHeaders.Header h : req.headers().entries()) {
            // Hop-by-hop headers meant for this proxy are not forwarded.
            if (h.name().toLowerCase().startsWith("proxy-")) continue;
            if (h.name().equalsIgnoreCase("connection")) continue;
            if (h.name().equalsIgnoreCase("content-length")) sawLength = true;
            out.headers().add(h.name(), h.value());
        }
        if (!sawLength && req.bodyUnsafe().length > 0) out.headers().set("Content-Length", req.bodyUnsafe().length);
        out.headers().set("Connection", "close");

        Routing.Route route = routing.route(host, port);
        String connectHost = routing.mapHost(host).orElse(host);
        Bootstrap bootstrap = new Bootstrap().group(loop).channel(NioSocketChannel.class);
        if (route.kind() != Routing.Kind.DIRECT) bootstrap.resolver(NoopAddressResolverGroup.INSTANCE);
        bootstrap.handler(new ChannelInitializer<SocketChannel>() {
            @Override protected void initChannel(SocketChannel ch) throws Exception {
                addRouteHandler(ch.pipeline(), route);
                if (useTls) {
                    SSLEngine engine = tls.newEngine(ch.alloc(), host, port);
                    if (verify) {
                        SSLParameters p = engine.getSSLParameters();
                        p.setEndpointIdentificationAlgorithm("HTTPS");
                        engine.setSSLParameters(p);
                    }
                    ch.pipeline().addLast("tls", new SslHandler(engine));
                }
                ch.pipeline().addLast(new ReadTimeoutHandler(30))
                    .addLast(new HttpClientCodec()).addLast(new HttpObjectAggregator(ProxyServer.MAX_BODY))
                    .addLast(new SimpleChannelInboundHandler<FullHttpResponse>() {
                        @Override protected void channelRead0(ChannelHandlerContext ctx, FullHttpResponse r) {
                            Optional<MessageMetadata.TlsInfo> info = Optional.empty();
                            SslHandler sh = ctx.pipeline().get(SslHandler.class);
                            if (sh != null) {
                                var s = sh.engine().getSession();
                                info = Optional.of(new MessageMetadata.TlsInfo(s.getProtocol(), s.getCipherSuite(), host));
                            }
                            done.complete(new Result(toModel(r), info));
                            ctx.close();
                        }
                        @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                            done.completeExceptionally(cause);
                            ctx.close();
                        }
                        @Override public void channelInactive(ChannelHandlerContext ctx) {
                            done.completeExceptionally(new java.io.IOException("upstream closed before a response"));
                        }
                    });
            }
        });
        bootstrap.connect(route.kind() == Routing.Kind.DIRECT ? new InetSocketAddress(connectHost, port)
            : InetSocketAddress.createUnresolved(connectHost, port)).addListener(f -> {
            if (!f.isSuccess()) { done.completeExceptionally(f.cause()); return; }
            Channel ch = ((io.netty.channel.ChannelFuture) f).channel();
            ch.writeAndFlush(out).addListener(w -> { if (!w.isSuccess()) { done.completeExceptionally(w.cause()); ch.close(); } });
        });
        return done;
    }

    static void addRouteHandler(io.netty.channel.ChannelPipeline p, Routing.Route route) {
        if (route.kind() == Routing.Kind.HTTP_PROXY) p.addLast(new HttpProxyHandler(new InetSocketAddress(route.host(), route.port())));
        else if (route.kind() == Routing.Kind.SOCKS5) p.addLast(new Socks5ProxyHandler(new InetSocketAddress(route.host(), route.port())));
    }

    static HttpResponse toModel(FullHttpResponse r) {
        List<HttpHeaders.Header> hs = new ArrayList<>();
        for (Map.Entry<String, String> e : r.headers().entries()) hs.add(new HttpHeaders.Header(e.getKey(), e.getValue()));
        return new HttpResponse(r.status().code(), r.status().reasonPhrase(),
            r.protocolVersion().equals(HttpVersion.HTTP_1_0) ? Protocol.HTTP_1_0 : Protocol.HTTP_1_1,
            new HttpHeaders(hs), ByteBufUtil.getBytes(r.content()), false);
    }
}
