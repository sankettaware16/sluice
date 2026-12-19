package dev.sluice.core.proxy;

import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/** Holds matching messages until a user (UI or API) forwards, edits or drops them. */
public final class InterceptQueue implements InterceptGate {
    public final class Held<T> {
        private final T original;
        private final CompletableFuture<Decision<T>> result;
        private Held(T original, CompletableFuture<Decision<T>> result) { this.original = original; this.result = result; }
        public T original() { return original; }
        public boolean forward() { return forward(original); }
        public boolean forward(T edited) { return release(this, result.complete(new Forward<>(edited))); }
        public boolean drop() { return release(this, result.complete(new Drop<>())); }
    }

    private volatile boolean enabled;
    private volatile Predicate<HttpRequest> requestRule = r -> true;
    private volatile Predicate<HttpResponse> responseRule = r -> false;
    private final List<Held<HttpRequest>> heldRequests = new CopyOnWriteArrayList<>();
    private final List<Held<HttpResponse>> heldResponses = new CopyOnWriteArrayList<>();

    public void setEnabled(boolean on) { this.enabled = on; }
    public boolean enabled() { return enabled; }
    public void setRequestRule(Predicate<HttpRequest> p) { this.requestRule = p; }
    public void setResponseRule(Predicate<HttpResponse> p) { this.responseRule = p; }
    public List<Held<HttpRequest>> pendingRequests() { return List.copyOf(heldRequests); }
    public List<Held<HttpResponse>> pendingResponses() { return List.copyOf(heldResponses); }

    @Override public CompletableFuture<Decision<HttpRequest>> request(HttpRequest r) {
        if (!enabled || !requestRule.test(r)) return CompletableFuture.completedFuture(new Forward<>(r));
        CompletableFuture<Decision<HttpRequest>> f = new CompletableFuture<>();
        heldRequests.add(new Held<>(r, f));
        return f;
    }

    @Override public CompletableFuture<Decision<HttpResponse>> response(HttpRequest q, HttpResponse r) {
        if (!enabled || !responseRule.test(r)) return CompletableFuture.completedFuture(new Forward<>(r));
        CompletableFuture<Decision<HttpResponse>> f = new CompletableFuture<>();
        heldResponses.add(new Held<>(r, f));
        return f;
    }

    /** Releases everything as forward (used when interception is switched off or on shutdown with forward). */
    public void releaseAllForwarding() {
        for (Held<HttpRequest> h : heldRequests) h.forward();
        for (Held<HttpResponse> h : heldResponses) h.forward();
    }

    private boolean release(Held<?> h, boolean won) {
        heldRequests.remove(h);
        heldResponses.remove(h);
        return won;
    }
}
