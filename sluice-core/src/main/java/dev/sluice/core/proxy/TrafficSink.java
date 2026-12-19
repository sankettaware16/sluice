package dev.sluice.core.proxy;

import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import java.util.Optional;

/** Receives every completed (or failed) exchange. */
public interface TrafficSink {
    void completed(HttpRequest request, Optional<HttpResponse> response, MessageMetadata metadata);
}
