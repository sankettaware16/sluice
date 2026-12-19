package dev.sluice.api.proxy;

import dev.sluice.api.http.HttpRequestResponse;

/** Receives proxy lifecycle events. */
public interface ProxyListener {
    default void processProxyMessage(boolean isRequest, HttpRequestResponse message) { }
}
