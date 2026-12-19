package dev.sluice.core.store;

import static org.junit.jupiter.api.Assertions.*;

import dev.sluice.core.msg.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectStoreTest {
    @TempDir Path dir;

    static HttpRequest req() {
        return new HttpRequest("GET", "/x?a=\u00e9", Protocol.HTTP_1_1,
            HttpHeaders.EMPTY.add("Host", "h").add("X-Dup", "1").add("x-dup", "2"), new byte[] {0, 1, (byte) 0xff}, false);
    }

    static HttpResponse resp() {
        return new HttpResponse(200, "OK", Protocol.HTTP_2, HttpHeaders.EMPTY.add("A", "b"), new byte[0], true);
    }

    static MessageMetadata md() {
        return new MessageMetadata(MessageMetadata.Tool.PROXY, Instant.ofEpochMilli(1234), "10.0.0.1:443",
            Optional.of(new MessageMetadata.TlsInfo("TLSv1.3", "TLS_AES_128_GCM_SHA256", "h")));
    }

    @Test void roundTripSurvivesCloseAndReopen() {
        Path f = dir.resolve("p.sluice");
        long id;
        try (ProjectStore s = ProjectStore.open(f)) {
            id = s.saveMessage(req(), Optional.of(resp()), md());
            s.saveMessage(req(), Optional.empty(), md());
            s.setComment(id, "note");
            s.putSetting("k", "v");
        }
        try (ProjectStore s = ProjectStore.open(f)) {
            ProjectStore.StoredMessage m = s.load(id).orElseThrow();
            assertEquals(req(), m.request());
            assertEquals(resp(), m.response().orElseThrow());
            assertEquals(md(), m.metadata());
            assertEquals("note", m.comment());
            assertEquals(2, s.listByTool(MessageMetadata.Tool.PROXY).size());
            assertTrue(s.listByTool(MessageMetadata.Tool.PROXY).get(1).response().isEmpty());
            assertEquals("v", s.getSetting("k").orElseThrow());
        }
    }

    @Test void migratesV1ToV2KeepingData() {
        Path f = dir.resolve("old.sluice");
        long id;
        try (ProjectStore s = ProjectStore.open(f, 1)) {
            assertEquals(1, s.schemaVersion());
            // v1 has no comment column: insert directly through the v1-compatible subset
            id = insertV1(s);
        }
        try (ProjectStore s = ProjectStore.open(f)) {
            assertEquals(2, s.schemaVersion());
            ProjectStore.StoredMessage m = s.load(id).orElseThrow();
            assertEquals(req(), m.request());
            assertNull(m.comment());
            s.setComment(id, "after");
            assertEquals("after", s.load(id).orElseThrow().comment());
        }
    }

    private long insertV1(ProjectStore s) {
        try {
            var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + s.file().toAbsolutePath());
            try (var ps = c.prepareStatement("INSERT INTO messages(tool,ts_ms,remote,tls_json,protocol,request,response) VALUES('PROXY',1,'r',NULL,'HTTP_1_1',?,NULL)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
                ps.setBytes(1, MessageCodec.encode(req()));
                ps.executeUpdate();
                try (var k = ps.getGeneratedKeys()) { k.next(); return k.getLong(1); }
            } finally { c.close(); }
        } catch (java.sql.SQLException e) { throw new StoreException(e); }
    }

    @Test void refusesNewerSchema() throws Exception {
        Path f = dir.resolve("new.sluice");
        try (ProjectStore s = ProjectStore.open(f)) { }
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + f.toAbsolutePath()); var st = c.createStatement()) {
            st.execute("PRAGMA user_version = 99");
        }
        assertThrows(StoreException.class, () -> ProjectStore.open(f));
    }

    @Test void snapshotIsIndependentCopy() {
        Path f = dir.resolve("p.sluice"), snap = dir.resolve("snap.sluice");
        try (ProjectStore s = ProjectStore.open(f)) {
            s.putSetting("a", "1");
            s.snapshot(snap);
            s.putSetting("a", "2");
            assertThrows(StoreException.class, () -> s.snapshot(snap));
        }
        try (ProjectStore s = ProjectStore.open(snap)) { assertEquals("1", s.getSetting("a").orElseThrow()); }
        assertTrue(Files.exists(snap));
    }

    @Test void configExportImportIsLosslessAndAtomic() {
        Path f = dir.resolve("p.sluice");
        try (ProjectStore s = ProjectStore.open(f)) {
            s.putSetting("quote", "a\"b\\c\nd\u00e9\u0001");
            s.putSetting("plain", "x");
            String json = s.exportConfig();
            try (ProjectStore t = ProjectStore.open(dir.resolve("q.sluice"))) {
                t.importConfig(json);
                assertEquals(s.allSettings(), t.allSettings());
                assertThrows(IllegalArgumentException.class, () -> t.importConfig("{\"a\":\"1\",\"b\":"));
                assertEquals(s.allSettings(), t.allSettings());
            }
        }
    }

    @Test void configJsonTable() {
        assertEquals(Map.of(), ConfigJson.read(" { } "));
        assertEquals(Map.of("a", "b"), ConfigJson.read("{\"a\":\"b\"}"));
        assertEquals("\u00e9", ConfigJson.read("{\"k\":\"\\u00e9\"}").get("k"));
        for (String bad : new String[] {"", "{", "{\"a\"}", "{\"a\":1}", "{\"a\":\"b\"}x", "[]"})
            assertThrows(IllegalArgumentException.class, () -> ConfigJson.read(bad), bad);
    }
}
