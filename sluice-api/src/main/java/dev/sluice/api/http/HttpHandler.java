package dev.sluice.api.http;

/** Called for every HTTP exchange flowing through the proxy. */
public interface HttpHandler {
    /** Process a completed exchange. Called on the Netty event loop; offload heavy work. */
    void processHttpMessage(HttpRequestResponse message, boolean isRequest);
}
