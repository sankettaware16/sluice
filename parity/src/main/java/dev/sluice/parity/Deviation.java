package dev.sluice.parity;

/** A difference between Sluice and Community Edition replay results. */
public record Deviation(
    String entryId,
    String field,
    String sluiceValue,
    String communityValue,
    Severity severity
) {
    public enum Severity { CRITICAL, NOTABLE, MINOR }
}
