package dev.sluice.core.proxy;

import java.util.Optional;

/** How the engine reaches origins: host overrides, upstream proxies and TLS pass-through. */
public interface Routing {
    enum Kind { DIRECT, HTTP_PROXY, SOCKS5 }

    record Route(Kind kind, String host, int port) {
        public static final Route DIRECT = new Route(Kind.DIRECT, "", 0);
    }

    /** Address to connect to instead of {@code host} (DNS override); the Host header and SNI stay unchanged. */
    default Optional<String> mapHost(String host) { return Optional.empty(); }

    default Route route(String host, int port) { return Route.DIRECT; }

    /** True when TLS to this host must be relayed untouched (no interception, no logging of content). */
    default boolean passThrough(String host, int port) { return false; }

    Routing DEFAULT = new Routing() { };
}
