package dev.sluice.core.store;

public final class StoreException extends RuntimeException {
    public StoreException(Throwable cause) { super(cause.getMessage(), cause); }
}
