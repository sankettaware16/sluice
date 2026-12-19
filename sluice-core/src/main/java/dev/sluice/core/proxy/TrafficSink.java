package dev.sluice.core.proxy;

import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.WebSocketFrame;
import java.util.Optional;

/** Receives every completed (or failed) exchange and every WebSocket frame. */
public interface TrafficSink {
    void completed(HttpRequest request, Optional<HttpResponse> response, MessageMetadata metadata);

    default void webSocketFrame(WebSocketFrame frame, String url, MessageMetadata metadata) { }

    default void webSocketClosed(String url, MessageMetadata metadata) { }
}
