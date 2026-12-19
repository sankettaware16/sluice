package dev.sluice.api.http;

/** Identifies a target service (host, port, TLS). */
public record HttpService(String host, int port, boolean secure) {
    public static HttpService from(String host, int port, boolean secure) {
        return new HttpService(host, port, secure);
    }
}
