package dev.sluice.core.proxy;

import dev.sluice.core.msg.WebSocketFrame;
import java.util.concurrent.CompletableFuture;

/** Decides what happens to a WebSocket frame in transit. */
public interface WebSocketGate {
    sealed interface Decision permits Forward, Drop { }
    record Forward(WebSocketFrame frame) implements Decision { }
    record Drop() implements Decision { }

    CompletableFuture<Decision> frame(WebSocketFrame frame);

    WebSocketGate PASS_THROUGH = f -> CompletableFuture.completedFuture(new Forward(f));
}
