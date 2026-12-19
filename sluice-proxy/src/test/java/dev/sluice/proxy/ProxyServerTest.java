package dev.sluice.proxy;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.WebSocketFrame;
import dev.sluice.core.proxy.*;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProxyServerTest {
    record Seen(HttpRequest req, Optional<HttpResponse> resp, MessageMetadata md) { }

    CertificateAuthority proxyCa = CertificateAuthority.generate("Proxy CA");
    CertificateAuthority originCa = CertificateAuthority.generate("Origin CA");
    List<Seen> seen = new CopyOnWriteArrayList<>();
    List<WebSocketFrame> wsFrames = new CopyOnWriteArrayList<>();
    AtomicReference<String> originSawHeader = new AtomicReference<>();
    HttpServer origin;
    HttpsServer originTls;
    ProxyServer proxy;
    InterceptQueue queue = new InterceptQueue();
    Rewriter rewriter = Rewriter.IDENTITY;
    EventLoopGroup wsGroup;
    Channel wsServer;

    @BeforeEach void up() throws Exception {
        origin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        origin.createContext("/", this::handle);
        origin.start();
        originTls = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        CertificateAuthority.Leaf l = originCa.leafFor("localhost");
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("k", l.key(), "x".toCharArray(), new java.security.cert.Certificate[] {l.cert(), l.root()});
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, "x".toCharArray());
        SSLContext sc = SSLContext.getInstance("TLS");
        sc.init(kmf.getKeyManagers(), null, null);
        originTls.setHttpsConfigurator(new HttpsConfigurator(sc));
        originTls.createContext("/", this::handle);
        originTls.start();
    }

    Routing routing = Routing.DEFAULT;

    void startProxy() throws Exception {
        TrafficSink sink = new TrafficSink() {
            @Override public void completed(HttpRequest request, Optional<HttpResponse> response, MessageMetadata metadata) {
                seen.add(new Seen(request, response, metadata));
            }
            @Override public void webSocketFrame(WebSocketFrame frame, String url, MessageMetadata metadata) {
                wsFrames.add(frame);
            }
        };
        proxy = new ProxyServer(new ProxyServer.Config("127.0.0.1", 0, false, true), proxyCa,
            sink, queue, rewriter, (s, h, p, pa) -> true, routing).start();
    }

    @AfterEach void down() {
        if (proxy != null) proxy.close();
        origin.stop(0);
        originTls.stop(0);
        if (wsServer != null) wsServer.close().syncUninterruptibly();
        if (wsGroup != null) wsGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
    }

    void handle(HttpExchange ex) throws IOException {
        originSawHeader.set(ex.getRequestHeaders().getFirst("X-Test"));
        byte[] in = ex.getRequestBody().readAllBytes();
        byte[] out = ("hello " + ex.getRequestMethod() + " " + ex.getRequestURI() + " " + new String(in, StandardCharsets.UTF_8))
            .getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("X-Origin", "yes");
        ex.sendResponseHeaders(200, out.length);
        ex.getResponseBody().write(out);
        ex.close();
    }

    HttpClient client(boolean trustProxyCa) throws Exception {
        HttpClient.Builder b = HttpClient.newBuilder().proxy(ProxySelector.of(new InetSocketAddress("127.0.0.1", proxy.port())))
            .connectTimeout(java.time.Duration.ofSeconds(5));
        if (trustProxyCa) {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(null, null);
            ks.setCertificateEntry("ca", proxyCa.rootCertificate());
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, tmf.getTrustManagers(), null);
            b.sslContext(sc);
        }
        return b.build();
    }

    java.net.http.HttpRequest.Builder get(String url) { return java.net.http.HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofSeconds(10)); }

    @Test void plainHttpIsForwardedAndLogged() throws Exception {
        startProxy();
        var r = client(false).send(get("http://127.0.0.1:" + origin.getAddress().getPort() + "/p?q=1")
            .POST(java.net.http.HttpRequest.BodyPublishers.ofString("body")).header("X-Test", "t").build(), BodyHandlers.ofString());
        assertEquals(200, r.statusCode());
        assertEquals("hello POST /p?q=1 body", r.body());
        assertEquals("yes", r.headers().firstValue("X-Origin").orElseThrow());
        assertEquals("t", originSawHeader.get());
        assertEquals(1, seen.size());
        assertEquals("POST", seen.get(0).req().method());
        assertEquals(200, seen.get(0).resp().orElseThrow().status());
    }

    @Test void httpsIsInterceptedWithSluiceCaAndLogged() throws Exception {
        startProxy();
        var r = client(true).send(get("https://localhost:" + originTls.getAddress().getPort() + "/s").build(), BodyHandlers.ofString());
        assertEquals("hello GET /s ", r.body());
        assertEquals(1, seen.size());
        assertTrue(seen.get(0).md().tls().isPresent());
        assertTrue(seen.get(0).md().remoteAddress().startsWith("localhost:"));
    }

    @Test void httpsFailsWithoutTrustingTheProxyCa() throws Exception {
        startProxy();
        assertThrows(IOException.class, () -> client(false).send(
            get("https://localhost:" + originTls.getAddress().getPort() + "/s").build(), BodyHandlers.ofString()));
    }

    @Test void interceptEditForwardAndDrop() throws Exception {
        startProxy();
        queue.setEnabled(true);
        var c = client(false);
        String base = "http://127.0.0.1:" + origin.getAddress().getPort();
        var fut = c.sendAsync(get(base + "/a").header("X-Test", "orig").build(), BodyHandlers.ofString());
        waitFor(() -> !queue.pendingRequests().isEmpty());
        assertFalse(fut.isDone());
        HttpRequest held = queue.pendingRequests().get(0).original();
        queue.pendingRequests().get(0).forward(held.withHeaders(held.headers().set("X-Test", "edited")));
        assertEquals(200, fut.get(10, TimeUnit.SECONDS).statusCode());
        assertEquals("edited", originSawHeader.get());

        var dropped = c.sendAsync(get(base + "/b").build(), BodyHandlers.ofString());
        waitFor(() -> !queue.pendingRequests().isEmpty());
        queue.pendingRequests().get(0).drop();
        assertThrows(Exception.class, () -> dropped.get(10, TimeUnit.SECONDS));
    }

    @Test void matchReplaceAppliesToRequestAndResponse() throws Exception {
        rewriter = new MatchReplace(List.of(
            MatchReplace.Rule.literal(MatchReplace.Target.REQUEST_HEADER, "X-Test: a", "X-Test: b"),
            MatchReplace.Rule.literal(MatchReplace.Target.RESPONSE_BODY, "hello", "HELLO")));
        startProxy();
        var r = client(false).send(get("http://127.0.0.1:" + origin.getAddress().getPort() + "/m").header("X-Test", "a").build(), BodyHandlers.ofString());
        assertEquals("b", originSawHeader.get());
        assertTrue(r.body().startsWith("HELLO"));
    }

    @Test void upstreamFailureYields502AndIsLogged() throws Exception {
        startProxy();
        var r = client(false).send(get("http://127.0.0.1:1/x").build(), BodyHandlers.ofString());
        assertEquals(502, r.statusCode());
        assertEquals(1, seen.size());
        assertTrue(seen.get(0).resp().isEmpty());
    }

    private static void waitFor(java.util.function.BooleanSupplier c) throws InterruptedException {
        for (int i = 0; i < 100 && !c.getAsBoolean(); i++) Thread.sleep(50);
        assertTrue(c.getAsBoolean(), "condition not reached");
    }

    @Test void passThroughRelaysTlsUntouchedAndLogsNothing() throws Exception {
        routing = new Routing() { @Override public boolean passThrough(String h, int p) { return h.equals("localhost"); } };
        startProxy();
        // client trusts only the ORIGIN CA: succeeds only if the proxy did not terminate TLS
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setCertificateEntry("ca", originCa.rootCertificate());
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        SSLContext sc = SSLContext.getInstance("TLS");
        sc.init(null, tmf.getTrustManagers(), null);
        var c = HttpClient.newBuilder().proxy(ProxySelector.of(new InetSocketAddress("127.0.0.1", proxy.port()))).sslContext(sc).build();
        var r = c.send(get("https://localhost:" + originTls.getAddress().getPort() + "/pt").build(), BodyHandlers.ofString());
        assertEquals("hello GET /pt ", r.body());
        assertTrue(seen.isEmpty());
    }

    @Test void hostMappingRedirectsConnectionButKeepsHostHeader() throws Exception {
        routing = new Routing() { @Override public Optional<String> mapHost(String h) { return h.equals("fake.test") ? Optional.of("127.0.0.1") : Optional.empty(); } };
        startProxy();
        var r = client(false).send(get("http://fake.test:" + origin.getAddress().getPort() + "/h").build(), BodyHandlers.ofString());
        assertEquals("hello GET /h ", r.body());
        assertEquals("fake.test:" + origin.getAddress().getPort(), seen.get(0).req().headers().first("Host").orElseThrow());
    }

    int startWsEchoServer() throws Exception {
        wsGroup = new NioEventLoopGroup(1);
        wsServer = new ServerBootstrap().group(wsGroup).channel(NioServerSocketChannel.class)
            .childHandler(new ChannelInitializer<SocketChannel>() {
                @Override protected void initChannel(SocketChannel ch) {
                    ch.pipeline().addLast(new HttpServerCodec())
                        .addLast(new HttpObjectAggregator(65536))
                        .addLast(new WebSocketServerProtocolHandler("/ws"))
                        .addLast(new SimpleChannelInboundHandler<TextWebSocketFrame>() {
                            @Override protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame msg) {
                                ctx.writeAndFlush(new TextWebSocketFrame("echo:" + msg.text()));
                            }
                        });
                }
            }).bind("127.0.0.1", 0).sync().channel();
        return ((InetSocketAddress) wsServer.localAddress()).getPort();
    }

    @Test void webSocketFramesAreRelayedAndLogged() throws Exception {
        int wsPort = startWsEchoServer();
        startProxy();
        CompletableFuture<String> received = new CompletableFuture<>();
        java.net.http.WebSocket ws = HttpClient.newBuilder()
            .proxy(ProxySelector.of(new InetSocketAddress("127.0.0.1", proxy.port())))
            .connectTimeout(java.time.Duration.ofSeconds(5)).build()
            .newWebSocketBuilder()
            .buildAsync(URI.create("ws://127.0.0.1:" + wsPort + "/ws"),
                new java.net.http.WebSocket.Listener() {
                    @Override public CompletionStage<?> onText(java.net.http.WebSocket webSocket, CharSequence data, boolean last) {
                        received.complete(data.toString());
                        return CompletableFuture.completedFuture(null);
                    }
                }).get(10, TimeUnit.SECONDS);
        ws.sendText("hello", true).get(5, TimeUnit.SECONDS);
        assertEquals("echo:hello", received.get(10, TimeUnit.SECONDS));
        ws.sendClose(java.net.http.WebSocket.NORMAL_CLOSURE, "bye").get(5, TimeUnit.SECONDS);
        // The upgrade exchange and at least 2 frames (send + receive) should be logged.
        waitFor(() -> !seen.isEmpty());
        assertTrue(seen.get(0).req().headers().first("Upgrade").orElse("").equalsIgnoreCase("websocket"));
        waitFor(() -> wsFrames.size() >= 2);
        assertTrue(wsFrames.stream().anyMatch(f -> f.direction() == WebSocketFrame.Direction.CLIENT_TO_SERVER));
        assertTrue(wsFrames.stream().anyMatch(f -> f.direction() == WebSocketFrame.Direction.SERVER_TO_CLIENT));
    }

    @Test void http2ClientIsHandledAndNormalisedToHttp1Upstream() throws Exception {
        startProxy();
        // Build a client that trusts the proxy CA and requests HTTP/2.
        KeyStore ks2 = KeyStore.getInstance("PKCS12");
        ks2.load(null, null);
        ks2.setCertificateEntry("ca", proxyCa.rootCertificate());
        TrustManagerFactory tmf2 = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf2.init(ks2);
        SSLContext sc2 = SSLContext.getInstance("TLS");
        sc2.init(null, tmf2.getTrustManagers(), null);
        var c = HttpClient.newBuilder()
            .proxy(ProxySelector.of(new InetSocketAddress("127.0.0.1", proxy.port())))
            .sslContext(sc2).version(HttpClient.Version.HTTP_2)
            .connectTimeout(java.time.Duration.ofSeconds(5)).build();
        // The origin is HTTP/1.1 only (HttpsServer doesn't speak h2), so this tests the
        // h2-to-h1 normalisation path: browser speaks h2 to Sluice, Sluice speaks h1 to origin.
        var r = c.send(get("https://localhost:" + originTls.getAddress().getPort() + "/h2test").build(), BodyHandlers.ofString());
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("hello GET /h2test"));
        assertEquals(1, seen.size());
        assertEquals("GET", seen.get(0).req().method());
    }

    @Test void upstreamHttpProxyChainCarriesPlainAndTlsTraffic() throws Exception {
        // proxy B is the upstream proxy (no interception of its own tunnels' content beyond sniffing)
        ProxyServer b = new ProxyServer(new ProxyServer.Config("127.0.0.1", 0, false, true), CertificateAuthority.generate("B"),
            (q, r, m) -> { }, InterceptGate.PASS_THROUGH, Rewriter.IDENTITY, (s, h, p, pa) -> true,
            new Routing() { @Override public boolean passThrough(String h, int p) { return true; } }).start();
        try {
            int bport = b.port();
            routing = new Routing() { @Override public Route route(String h, int p) { return new Route(Kind.HTTP_PROXY, "127.0.0.1", bport); } };
            startProxy();
            var r = client(false).send(get("http://127.0.0.1:" + origin.getAddress().getPort() + "/chain").build(), BodyHandlers.ofString());
            assertEquals("hello GET /chain ", r.body());
            var s = client(true).send(get("https://localhost:" + originTls.getAddress().getPort() + "/chain-tls").build(), BodyHandlers.ofString());
            assertEquals("hello GET /chain-tls ", s.body());
            assertEquals(2, seen.size());
        } finally { b.close(); }
    }
}
