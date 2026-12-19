package dev.sluice.core.msg;

import java.nio.charset.StandardCharsets;

/** Shared HTTP/1 head serialisation. */
final class Wire {
    private Wire() { }

    static byte[] join(StringBuilder startLine, HttpHeaders headers, byte[] body) {
        for (HttpHeaders.Header h : headers.entries()) startLine.append(h.name()).append(": ").append(h.value()).append("\r\n");
        startLine.append("\r\n");
        byte[] head = startLine.toString().getBytes(StandardCharsets.ISO_8859_1);
        byte[] out = new byte[head.length + body.length];
        System.arraycopy(head, 0, out, 0, head.length);
        System.arraycopy(body, 0, out, head.length, body.length);
        return out;
    }
}
