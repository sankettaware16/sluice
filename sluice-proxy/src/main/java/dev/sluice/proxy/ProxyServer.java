package dev.sluice.proxy;

import dev.sluice.core.proxy.InterceptGate;
import dev.sluice.core.proxy.Rewriter;
import dev.sluice.core.proxy.Routing;
import dev.sluice.core.proxy.ScopeMatcher;
import dev.sluice.core.proxy.TrafficSink;
import dev.sluice.core.proxy.WebSocketGate;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.ssl.ApplicationProtocolConfig;
import io.netty.handler.ssl.ApplicationProtocolNames;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** HTTP/1.1 intercepting proxy listener: plain forward proxy, CONNECT with TLS interception, invisible (origin-form) requests. */
public final class ProxyServer implements AutoCloseable {
    /** @param verifyUpstream validate upstream TLS certificates and host names. */
    public record Config(String bindAddress, int port, boolean verifyUpstream, boolean logOutOfScope) { }

    static final int MAX_BODY = 32 * 1024 * 1024;

    private final Config config;
    private final CertificateAuthority ca;
    final TrafficSink sink;
    final InterceptGate gate;
    final Rewriter rewriter;
    final ScopeMatcher scope;
    final Routing routing;
    final WebSocketGate wsGate;
    final UpstreamClient upstream;
    private final Map<String, SslContext> serverContexts = new ConcurrentHashMap<>();
    private EventLoopGroup boss;
    private EventLoopGroup workers;
    private Channel channel;

    public ProxyServer(Config config, CertificateAuthority ca, TrafficSink sink, InterceptGate gate,
                       Rewriter rewriter, ScopeMatcher scope) {
        this(config, ca, sink, gate, rewriter, scope, Routing.DEFAULT, WebSocketGate.PASS_THROUGH);
    }

    public ProxyServer(Config config, CertificateAuthority ca, TrafficSink sink, InterceptGate gate,
                       Rewriter rewriter, ScopeMatcher scope, Routing routing) {
        this(config, ca, sink, gate, rewriter, scope, routing, WebSocketGate.PASS_THROUGH);
    }

    public ProxyServer(Config config, CertificateAuthority ca, TrafficSink sink, InterceptGate gate,
                       Rewriter rewriter, ScopeMatcher scope, Routing routing, WebSocketGate wsGate) {
        this.routing = routing;
        this.wsGate = wsGate;
        this.config = config;
        this.ca = ca;
        this.sink = sink;
        this.gate = gate;
        this.rewriter = rewriter;
        this.scope = scope;
        this.upstream = new UpstreamClient(config.verifyUpstream());
    }

    public ProxyServer start() throws InterruptedException {
        boss = new NioEventLoopGroup(1);
        workers = new NioEventLoopGroup();
        channel = new ServerBootstrap().group(boss, workers).channel(NioServerSocketChannel.class)
            .childHandler(new ChannelInitializer<SocketChannel>() {
                @Override protected void initChannel(SocketChannel ch) {
                    ch.pipeline().addLast("codec", new HttpServerCodec())
                        .addLast("agg", new HttpObjectAggregator(MAX_BODY))
                        .addLast("proxy", new FrontendHandler(ProxyServer.this));
                }
            }).bind(config.bindAddress(), config.port()).sync().channel();
        return this;
    }

    public int port() { return ((InetSocketAddress) channel.localAddress()).getPort(); }

    /** Send a request to the given host/port, bypassing intercept. Used by Repeater, Intruder, etc. */
    public java.util.concurrent.CompletableFuture<UpstreamClient.Result> sendDirect(
            io.netty.channel.EventLoop loop, String host, int port, boolean useTls,
            dev.sluice.core.msg.HttpRequest req) {
        return upstream.send(loop, host, port, useTls, req, routing);
    }

    boolean logOutOfScope() { return config.logOutOfScope(); }

    SslContext serverContextFor(String host) {
        return serverContexts.computeIfAbsent(host, h -> {
            try {
                CertificateAuthority.Leaf l = ca.leafFor(h);
                return SslContextBuilder.forServer(l.key(), l.cert(), l.root())
                    .applicationProtocolConfig(new ApplicationProtocolConfig(
                        ApplicationProtocolConfig.Protocol.ALPN,
                        ApplicationProtocolConfig.SelectorFailureBehavior.NO_ADVERTISE,
                        ApplicationProtocolConfig.SelectedListenerFailureBehavior.ACCEPT,
                        ApplicationProtocolNames.HTTP_2, ApplicationProtocolNames.HTTP_1_1))
                    .build();
            } catch (Exception e) { throw new IllegalStateException("TLS context for " + h, e); }
        });
    }

    @Override public void close() {
        if (channel != null) channel.close().syncUninterruptibly();
        if (boss != null) boss.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
        if (workers != null) workers.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
    }
}
