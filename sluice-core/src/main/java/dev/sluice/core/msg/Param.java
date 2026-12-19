package dev.sluice.core.msg;

/** A request parameter; the model for scanner/Intruder insertion points. */
public record Param(Type type, String name, String value) {
    public enum Type { QUERY, BODY_FORM, COOKIE, MULTIPART }
}
