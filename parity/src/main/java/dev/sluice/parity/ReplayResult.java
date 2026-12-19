package dev.sluice.parity;

/** Result from replaying a corpus entry through a proxy. */
public record ReplayResult(
    String entryId,
    String proxy,
    int status,
    int bodyLength,
    long latencyMs,
    String error
) {
    public boolean succeeded() { return error == null || error.isEmpty(); }
}
