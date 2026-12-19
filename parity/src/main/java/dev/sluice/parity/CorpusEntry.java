package dev.sluice.parity;

/** A single request/response pair from the replay corpus. */
public record CorpusEntry(
    String id,
    String method,
    String url,
    String requestRaw,
    String expectedStatusRange,
    String tags
) {
    public static CorpusEntry of(String id, String method, String url, String requestRaw) {
        return new CorpusEntry(id, method, url, requestRaw, "2xx", "");
    }
}
