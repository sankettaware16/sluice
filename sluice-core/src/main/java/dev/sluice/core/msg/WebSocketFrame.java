package dev.sluice.core.msg;

import java.util.Arrays;
import java.util.Objects;

public record WebSocketFrame(Direction direction, Opcode opcode, boolean fin, byte[] payload) {
    public enum Direction { CLIENT_TO_SERVER, SERVER_TO_CLIENT }
    public enum Opcode { CONTINUATION, TEXT, BINARY, CLOSE, PING, PONG }

    public WebSocketFrame { payload = payload.clone(); }

    @Override public byte[] payload() { return payload.clone(); }

    public byte[] payloadUnsafe() { return payload; }

    @Override public boolean equals(Object o) {
        return o instanceof WebSocketFrame f && direction == f.direction && opcode == f.opcode
            && fin == f.fin && Arrays.equals(payload, f.payload);
    }

    @Override public int hashCode() { return 31 * Objects.hash(direction, opcode, fin) + Arrays.hashCode(payload); }
}
