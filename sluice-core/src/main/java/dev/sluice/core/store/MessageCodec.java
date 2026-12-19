package dev.sluice.core.store;

import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Lossless length-prefixed binary encoding of messages; never normalises. */
final class MessageCodec {
    private MessageCodec() { }

    static byte[] encode(HttpRequest r) {
        return write(out -> {
            str(out, r.method()); str(out, r.target());
            out.writeByte(r.protocol().ordinal()); out.writeBoolean(r.streaming());
            headers(out, r.headers()); bytes(out, r.bodyUnsafe());
        });
    }

    static byte[] encode(HttpResponse r) {
        return write(out -> {
            out.writeInt(r.status()); str(out, r.reason());
            out.writeByte(r.protocol().ordinal()); out.writeBoolean(r.streaming());
            headers(out, r.headers()); bytes(out, r.bodyUnsafe());
        });
    }

    static HttpRequest decodeRequest(byte[] data) {
        return read(data, in -> {
            String m = str(in), t = str(in);
            Protocol p = Protocol.values()[in.readByte()];
            boolean s = in.readBoolean();
            return new HttpRequest(m, t, p, headers(in), bytes(in), s);
        });
    }

    static HttpResponse decodeResponse(byte[] data) {
        return read(data, in -> {
            int st = in.readInt(); String reason = str(in);
            Protocol p = Protocol.values()[in.readByte()];
            boolean s = in.readBoolean();
            return new HttpResponse(st, reason, p, headers(in), bytes(in), s);
        });
    }

    private interface Writer { void write(DataOutputStream out) throws IOException; }
    private interface Reader<T> { T read(DataInputStream in) throws IOException; }

    private static byte[] write(Writer w) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(b)) { w.write(out); }
        catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }

    private static <T> T read(byte[] data, Reader<T> r) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) { return r.read(in); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void str(DataOutputStream o, String s) throws IOException { bytes(o, s.getBytes(StandardCharsets.UTF_8)); }
    private static void bytes(DataOutputStream o, byte[] b) throws IOException { o.writeInt(b.length); o.write(b); }
    private static String str(DataInputStream i) throws IOException { return new String(bytes(i), StandardCharsets.UTF_8); }
    private static byte[] bytes(DataInputStream i) throws IOException { byte[] b = new byte[i.readInt()]; i.readFully(b); return b; }

    private static void headers(DataOutputStream o, HttpHeaders h) throws IOException {
        o.writeInt(h.entries().size());
        for (HttpHeaders.Header e : h.entries()) { str(o, e.name()); str(o, e.value()); }
    }

    private static HttpHeaders headers(DataInputStream i) throws IOException {
        int n = i.readInt();
        List<HttpHeaders.Header> l = new ArrayList<>(n);
        for (int k = 0; k < n; k++) l.add(new HttpHeaders.Header(str(i), str(i)));
        return new HttpHeaders(l);
    }
}
