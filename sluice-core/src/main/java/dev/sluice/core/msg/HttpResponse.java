package dev.sluice.core.msg;

import java.util.Arrays;
import java.util.Objects;

/** Immutable response. */
public record HttpResponse(int status, String reason, Protocol protocol, HttpHeaders headers,
                           byte[] body, boolean streaming) {
    public HttpResponse { body = body.clone(); }

    /** Safe accessor: returns a copy. */
    @Override public byte[] body() { return body.clone(); }

    /** Engine-only accessor: internal array, never modify. */
    public byte[] bodyUnsafe() { return body; }

    /** A replaced body is complete and buffered, so the streaming flag is cleared. */
    public HttpResponse withBody(byte[] b) { return new HttpResponse(status, reason, protocol, headers, b, false); }

    public byte[] toHttp1Bytes() {
        StringBuilder sb = new StringBuilder(protocol == Protocol.HTTP_1_0 ? "HTTP/1.0 " : "HTTP/1.1 ")
            .append(status).append(' ').append(reason).append("\r\n");
        return Wire.join(sb, headers, body);
    }

    @Override public boolean equals(Object o) {
        return o instanceof HttpResponse r && status == r.status && streaming == r.streaming
            && reason.equals(r.reason) && protocol == r.protocol && headers.equals(r.headers)
            && Arrays.equals(body, r.body);
    }

    @Override public int hashCode() {
        return 31 * Objects.hash(status, reason, protocol, headers, streaming) + Arrays.hashCode(body);
    }
}
