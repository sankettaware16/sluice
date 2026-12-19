package dev.sluice.api.scanner;

/** Represents a point in a request where payloads can be inserted. */
public interface InsertionPoint {
    enum Type { URL_PARAMETER, BODY_PARAMETER, COOKIE, HEADER, URL_FILENAME, URL_FOLDER, ENTIRE_BODY, PARAMETER_NAME,
                 XML_ATTRIBUTE, MULTIPART_PARAM, JSON_NESTED }

    String name();
    Type type();
    String baseValue();

    /** Build a request with the given payload at this insertion point. */
    byte[] buildRequest(byte[] payload);
}
