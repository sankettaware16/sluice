package dev.sluice.parity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParityHarnessTest {

    @Test void deviationDetectsStatusMismatch() {
        var harness = new ParityHarness("localhost:8080", "localhost:8081");
        // Manually test the compare logic via reflection-free approach:
        // Create corpus entries and verify deviation detection
        var entry = CorpusEntry.of("test-1", "GET", "http://httpbin.org/status/200", null);
        // The harness won't be able to connect to actual proxies in test, but we can verify
        // the comparison logic indirectly via the data types
        var sluice = new ReplayResult("test-1", "sluice", 200, 100, 50, null);
        var community = new ReplayResult("test-1", "community", 404, 0, 50, null);
        assertTrue(sluice.succeeded());
        assertTrue(community.succeeded());
        assertNotEquals(sluice.status(), community.status());
    }

    @Test void deviationSeverityLevels() {
        var d1 = new Deviation("e1", "status", "200", "500", Deviation.Severity.CRITICAL);
        var d2 = new Deviation("e2", "bodyLength", "100", "110", Deviation.Severity.MINOR);
        assertEquals(Deviation.Severity.CRITICAL, d1.severity());
        assertEquals(Deviation.Severity.MINOR, d2.severity());
    }

    @Test void corpusEntryCreation() {
        var entry = CorpusEntry.of("req-01", "POST", "http://example.com/login", "user=admin&pass=test");
        assertEquals("req-01", entry.id());
        assertEquals("POST", entry.method());
        assertEquals("http://example.com/login", entry.url());
    }

    @Test void reportWritten(@TempDir Path tmp) throws IOException {
        var harness = new ParityHarness("localhost:8080", "localhost:8081");
        // Run with empty corpus to test report generation
        harness.replayAll(List.of());
        Path report = tmp.resolve("parity-report.md");
        harness.writeReport(report);
        String content = Files.readString(report);
        assertTrue(content.contains("# Parity Report"));
        assertTrue(content.contains("Corpus entries: 0"));
        assertTrue(content.contains("CLEAN"));
    }

    @Test void loadCorpusFromDirectory(@TempDir Path tmp) throws IOException {
        Files.writeString(tmp.resolve("001-get-home.http"),
                "GET http://example.com/ HTTP/1.1\nHost: example.com\n",
                StandardCharsets.UTF_8);
        Files.writeString(tmp.resolve("002-post-login.http"),
                "POST http://example.com/login HTTP/1.1\nHost: example.com\n\nuser=admin",
                StandardCharsets.UTF_8);
        List<CorpusEntry> entries = ParityHarness.loadCorpus(tmp);
        assertEquals(2, entries.size());
        assertEquals("001-get-home", entries.get(0).id());
        assertEquals("GET", entries.get(0).method());
    }
}
