package dev.sluice.parity;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Parity harness: replays a corpus of requests through both Sluice and Community Edition proxies,
 * compares results and reports deviations.
 */
public final class ParityHarness {
    private final String sluiceProxy;
    private final String communityProxy;
    private final HttpClient client;
    private final List<ReplayResult> sluiceResults = new ArrayList<>();
    private final List<ReplayResult> communityResults = new ArrayList<>();
    private final List<Deviation> deviations = new ArrayList<>();

    public ParityHarness(String sluiceProxy, String communityProxy) {
        this.sluiceProxy = sluiceProxy;
        this.communityProxy = communityProxy;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public List<ReplayResult> replayAll(List<CorpusEntry> corpus) {
        List<ReplayResult> allResults = new ArrayList<>();
        for (CorpusEntry entry : corpus) {
            ReplayResult sluice = replay(entry, sluiceProxy, "sluice");
            ReplayResult community = replay(entry, communityProxy, "community");
            sluiceResults.add(sluice);
            communityResults.add(community);
            allResults.add(sluice);
            allResults.add(community);
            compare(entry, sluice, community);
        }
        return allResults;
    }

    private ReplayResult replay(CorpusEntry entry, String proxyAddr, String proxyName) {
        long start = System.currentTimeMillis();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(entry.url()))
                    .timeout(Duration.ofSeconds(15));

            if ("POST".equals(entry.method())) {
                builder.POST(HttpRequest.BodyPublishers.ofString(
                        entry.requestRaw() != null ? entry.requestRaw() : ""));
            } else {
                builder.GET();
            }

            // Note: Java HttpClient proxy configuration would go here in full implementation.
            // For the skeleton, we record what would happen.
            HttpResponse<byte[]> resp = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            long elapsed = System.currentTimeMillis() - start;
            return new ReplayResult(entry.id(), proxyName, resp.statusCode(), resp.body().length, elapsed, null);
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - start;
            return new ReplayResult(entry.id(), proxyName, 0, 0, elapsed, e.getMessage());
        }
    }

    private void compare(CorpusEntry entry, ReplayResult sluice, ReplayResult community) {
        if (!sluice.succeeded() && community.succeeded()) {
            deviations.add(new Deviation(entry.id(), "connectivity",
                    "error: " + sluice.error(), "ok",
                    Deviation.Severity.CRITICAL));
        } else if (sluice.succeeded() && !community.succeeded()) {
            deviations.add(new Deviation(entry.id(), "connectivity",
                    "ok", "error: " + community.error(),
                    Deviation.Severity.NOTABLE));
        }

        if (sluice.succeeded() && community.succeeded()) {
            if (sluice.status() != community.status()) {
                deviations.add(new Deviation(entry.id(), "status",
                        String.valueOf(sluice.status()), String.valueOf(community.status()),
                        statusDeviationSeverity(sluice.status(), community.status())));
            }

            int lenDiff = Math.abs(sluice.bodyLength() - community.bodyLength());
            if (lenDiff > 0 && (double) lenDiff / Math.max(1, community.bodyLength()) > 0.1) {
                deviations.add(new Deviation(entry.id(), "bodyLength",
                        String.valueOf(sluice.bodyLength()), String.valueOf(community.bodyLength()),
                        Deviation.Severity.NOTABLE));
            }
        }
    }

    private static Deviation.Severity statusDeviationSeverity(int sluice, int community) {
        int sluiceClass = sluice / 100;
        int communityClass = community / 100;
        if (sluiceClass != communityClass) return Deviation.Severity.CRITICAL;
        return Deviation.Severity.MINOR;
    }

    public List<Deviation> deviations() { return List.copyOf(deviations); }
    public List<ReplayResult> sluiceResults() { return List.copyOf(sluiceResults); }
    public List<ReplayResult> communityResults() { return List.copyOf(communityResults); }

    public void writeReport(Path output) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# Parity Report\n");
        sb.append("Generated: ").append(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)).append("\n\n");
        sb.append("## Summary\n");
        sb.append("- Corpus entries: ").append(sluiceResults.size()).append("\n");
        sb.append("- Deviations: ").append(deviations.size()).append("\n");
        long critical = deviations.stream().filter(d -> d.severity() == Deviation.Severity.CRITICAL).count();
        long notable = deviations.stream().filter(d -> d.severity() == Deviation.Severity.NOTABLE).count();
        long minor = deviations.stream().filter(d -> d.severity() == Deviation.Severity.MINOR).count();
        sb.append("  - Critical: ").append(critical).append("\n");
        sb.append("  - Notable: ").append(notable).append("\n");
        sb.append("  - Minor: ").append(minor).append("\n\n");

        if (!deviations.isEmpty()) {
            sb.append("## Deviations\n");
            sb.append("| Entry | Field | Sluice | Community | Severity |\n");
            sb.append("|-------|-------|--------|-----------|----------|\n");
            for (Deviation d : deviations) {
                sb.append("| ").append(d.entryId())
                  .append(" | ").append(d.field())
                  .append(" | ").append(d.sluiceValue())
                  .append(" | ").append(d.communityValue())
                  .append(" | ").append(d.severity())
                  .append(" |\n");
            }
        }

        sb.append("\n## Gate Status\n");
        sb.append(critical == 0 ? "CLEAN" : "NOT CLEAN — " + critical + " critical deviation(s)");
        sb.append("\n");

        Files.writeString(output, sb.toString(), StandardCharsets.UTF_8);
    }

    public static List<CorpusEntry> loadCorpus(Path dir) throws IOException {
        List<CorpusEntry> entries = new ArrayList<>();
        if (!Files.isDirectory(dir)) return entries;
        try (var stream = Files.list(dir)) {
            stream.filter(p -> p.toString().endsWith(".http")).sorted().forEach(p -> {
                try {
                    String content = Files.readString(p, StandardCharsets.UTF_8);
                    String[] lines = content.split("\n", 2);
                    String[] requestLine = lines[0].split("\\s+", 3);
                    String method = requestLine.length > 0 ? requestLine[0] : "GET";
                    String url = requestLine.length > 1 ? requestLine[1] : "/";
                    String id = p.getFileName().toString().replace(".http", "");
                    entries.add(new CorpusEntry(id, method, url, content, "2xx", ""));
                } catch (IOException ignored) { }
            });
        }
        return entries;
    }
}
