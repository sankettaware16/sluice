package dev.sluice.core.msg;

import java.time.Instant;
import java.util.Optional;

/** Out-of-band facts about a message; persistence keys on these. */
public record MessageMetadata(Tool source, Instant timestamp, String remoteAddress,
                              Optional<TlsInfo> tls) {
    public enum Tool { PROXY, REPEATER, INTRUDER, SCANNER, SEQUENCER, EXTENSION, COLLABORATOR, OTHER }

    public record TlsInfo(String protocol, String cipherSuite, String serverName) { }
}
