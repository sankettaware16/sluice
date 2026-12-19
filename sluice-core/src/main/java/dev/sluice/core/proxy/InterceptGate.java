package dev.sluice.core.proxy;

import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.util.concurrent.CompletableFuture;

/** Decides, possibly after a human edit, what happens to an in-flight message. Never blocks the caller. */
public interface InterceptGate {
    sealed interface Decision<T> permits Forward, Drop { }
    record Forward<T>(T message) implements Decision<T> { }
    record Drop<T>() implements Decision<T> { }

    CompletableFuture<Decision<HttpRequest>> request(HttpRequest request);

    CompletableFuture<Decision<HttpResponse>> response(HttpRequest request, HttpResponse response);

    InterceptGate PASS_THROUGH = new InterceptGate() {
        @Override public CompletableFuture<Decision<HttpRequest>> request(HttpRequest r) {
            return CompletableFuture.completedFuture(new Forward<>(r));
        }
        @Override public CompletableFuture<Decision<HttpResponse>> response(HttpRequest q, HttpResponse r) {
            return CompletableFuture.completedFuture(new Forward<>(r));
        }
    };
}
