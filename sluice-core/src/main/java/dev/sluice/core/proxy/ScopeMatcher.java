package dev.sluice.core.proxy;

public interface ScopeMatcher {
    boolean inScope(String scheme, String host, int port, String path);
}
