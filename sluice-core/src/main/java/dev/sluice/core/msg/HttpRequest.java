package dev.sluice.core.msg;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

/** Immutable request. For HTTP/2 the pseudo-headers are held in {@code headers}. */
public record HttpRequest(String method, String target, Protocol protocol, HttpHeaders headers,
                          byte[] body, boolean streaming) {
    public HttpRequest { body = body.clone(); }

    /** Safe accessor: returns a copy. */
    @Override public byte[] body() { return body.clone(); }

    /**
     * Engine-only accessor: returns the internal array without copying. Callers MUST NOT
     * modify it; it exists so the proxy hot path avoids a copy per access.
     */
    public byte[] bodyUnsafe() { return body; }

    public HttpRequest withHeaders(HttpHeaders h) { return new HttpRequest(method, target, protocol, h, body, streaming); }

    /** A replaced body is complete and buffered, so the streaming flag is cleared. */
    public HttpRequest withBody(byte[] b) { return new HttpRequest(method, target, protocol, headers, b, false); }

    /** Wire form for HTTP/1.x exactly as stored; no normalisation. */
    public byte[] toHttp1Bytes() {
        StringBuilder sb = new StringBuilder(method).append(' ').append(target).append(' ')
            .append(protocol == Protocol.HTTP_1_0 ? "HTTP/1.0" : "HTTP/1.1").append("\r\n");
        return Wire.join(sb, headers, body);
    }

    @Override public boolean equals(Object o) {
        return o instanceof HttpRequest r && streaming == r.streaming && method.equals(r.method)
            && target.equals(r.target) && protocol == r.protocol && headers.equals(r.headers)
            && Arrays.equals(body, r.body);
    }

    @Override public int hashCode() {
        return 31 * Objects.hash(method, target, protocol, headers, streaming) + Arrays.hashCode(body);
    }
}
