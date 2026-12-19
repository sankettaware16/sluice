package dev.sluice.core.http;

import java.net.HttpCookie;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Thread-safe cookie jar that tracks cookies across proxy sessions. */
public final class CookieJar {
    private final Map<String, List<StoredCookie>> cookies = new ConcurrentHashMap<>();

    public record StoredCookie(String name, String value, String domain, String path,
                               boolean secure, boolean httpOnly, Instant expires) {
        public boolean isExpired() {
            return expires != null && Instant.now().isAfter(expires);
        }

        public boolean matchesDomain(String host) {
            if (domain == null) return false;
            return host.equalsIgnoreCase(domain) || host.endsWith("." + domain);
        }

        public boolean matchesPath(String requestPath) {
            if (path == null || path.isEmpty()) return true;
            return requestPath.startsWith(path);
        }
    }

    /** Store a cookie from a Set-Cookie header value. */
    public void store(String domain, String setCookieHeader) {
        try {
            List<HttpCookie> parsed = HttpCookie.parse("Set-Cookie: " + setCookieHeader);
            for (HttpCookie hc : parsed) {
                String cookieDomain = hc.getDomain() != null ? hc.getDomain() : domain;
                if (cookieDomain.startsWith(".")) cookieDomain = cookieDomain.substring(1);
                Instant expires = hc.getMaxAge() > 0 ? Instant.now().plusSeconds(hc.getMaxAge()) : null;
                StoredCookie sc = new StoredCookie(hc.getName(), hc.getValue(), cookieDomain,
                        hc.getPath(), hc.getSecure(), hc.isHttpOnly(), expires);
                cookies.computeIfAbsent(cookieDomain, k -> Collections.synchronizedList(new ArrayList<>()));
                List<StoredCookie> domainCookies = cookies.get(cookieDomain);
                domainCookies.removeIf(c -> c.name().equals(sc.name()) && Objects.equals(c.path(), sc.path()));
                domainCookies.add(sc);
            }
        } catch (Exception ignored) {}
    }

    /** Get cookies matching the given host and path. */
    public List<StoredCookie> getCookies(String host, String path, boolean secure) {
        List<StoredCookie> result = new ArrayList<>();
        for (var entry : cookies.entrySet()) {
            for (StoredCookie sc : entry.getValue()) {
                if (!sc.isExpired() && sc.matchesDomain(host) && sc.matchesPath(path)) {
                    if (!sc.secure() || secure) {
                        result.add(sc);
                    }
                }
            }
        }
        return result;
    }

    /** Format cookies for a Cookie request header. */
    public String cookieHeader(String host, String path, boolean secure) {
        return getCookies(host, path, secure).stream()
                .map(c -> c.name() + "=" + c.value())
                .collect(Collectors.joining("; "));
    }

    /** Get all stored cookies. */
    public List<StoredCookie> allCookies() {
        List<StoredCookie> all = new ArrayList<>();
        cookies.values().forEach(all::addAll);
        all.removeIf(StoredCookie::isExpired);
        return all;
    }

    /** Clear all cookies. */
    public void clear() { cookies.clear(); }

    /** Number of stored cookies (excluding expired). */
    public int size() {
        return (int) cookies.values().stream().flatMap(Collection::stream).filter(c -> !c.isExpired()).count();
    }
}
