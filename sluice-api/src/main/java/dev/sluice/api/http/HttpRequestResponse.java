package dev.sluice.api.http;

/** Pairs a request with its response (response may be null if the exchange failed). */
public record HttpRequestResponse(HttpService service, byte[] request, byte[] response, String comment) {
    public HttpRequestResponse(HttpService service, byte[] request, byte[] response) {
        this(service, request, response, "");
    }
}
