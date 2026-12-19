package dev.sluice.core.proxy;

import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;

/** Transforms messages in flight; identity by default. */
public interface Rewriter {
    HttpRequest rewriteRequest(HttpRequest request);

    HttpResponse rewriteResponse(HttpResponse response);

    Rewriter IDENTITY = new Rewriter() {
        @Override public HttpRequest rewriteRequest(HttpRequest r) { return r; }
        @Override public HttpResponse rewriteResponse(HttpResponse r) { return r; }
    };
}
