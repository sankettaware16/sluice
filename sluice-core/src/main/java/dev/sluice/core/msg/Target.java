package dev.sluice.core.msg;

import java.net.URI;
import java.util.Optional;

/** Parsed request target: scheme, host, port, path, query. */
public record Target(String scheme, String host, int port, String path, String query) {
    /** Parses an origin-form ("/p?q") or absolute-form ("http://h:80/p?q") target; origin-form needs host info. */
    public static Target parse(String target, String hostHeader, boolean tls) {
        String scheme = tls ? "https" : "http";
        String hostPort = hostHeader;
        String rest = target;
        if (target.contains("://")) {
            URI u = URI.create(target);
            scheme = u.getScheme();
            hostPort = u.getRawAuthority();
            rest = (u.getRawPath() == null || u.getRawPath().isEmpty() ? "/" : u.getRawPath())
                + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
        }
        String host = hostPort == null ? "" : hostPort;
        int port = scheme.equals("https") ? 443 : 80;
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            if (end < 0) end = host.length() - 1;
            if (host.length() > end + 2 && host.charAt(end + 1) == ':') {
                try { port = Integer.parseInt(host.substring(end + 2)); } catch (NumberFormatException ignored) {}
            }
            host = host.substring(1, end > 0 ? end : host.length());
        } else {
            int c = host.lastIndexOf(':');
            if (c >= 0) {
                try { port = Integer.parseInt(host.substring(c + 1)); } catch (NumberFormatException ignored) {}
                host = host.substring(0, c);
            }
        }
        int q = rest.indexOf('?');
        return new Target(scheme, host, port, q < 0 ? rest : rest.substring(0, q), q < 0 ? "" : rest.substring(q + 1));
    }

    public Optional<String> queryValue(String name) {
        return Params.query(query).stream().filter(p -> p.name().equals(name)).map(Param::value).findFirst();
    }
}
