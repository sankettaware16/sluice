package dev.sluice.app.scanner;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Basic web crawler that discovers URLs by following links and forms. */
public final class Crawler {
    private static final Pattern HREF = Pattern.compile("(?:href|src|action)\\s*=\\s*[\"']([^\"'#]+)", Pattern.CASE_INSENSITIVE);
    private static final int DEFAULT_MAX_DEPTH = 3;
    private static final int MAX_URLS = 500;

    private final HttpClient client;
    private final int maxDepth;
    private final java.util.function.Predicate<String> scopeFilter;

    public Crawler(java.util.function.Predicate<String> scopeFilter, int maxDepth) {
        this.scopeFilter = scopeFilter;
        this.maxDepth = maxDepth;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .proxy(ProxySelector.of(new InetSocketAddress("127.0.0.1", 8080)))
                .build();
    }

    public Crawler(java.util.function.Predicate<String> scopeFilter) {
        this(scopeFilter, DEFAULT_MAX_DEPTH);
    }

    public record CrawlResult(Set<String> discoveredUrls, Map<String, String> errors) {}

    public CrawlResult crawl(String seedUrl) {
        Set<String> visited = ConcurrentHashMap.newKeySet();
        Set<String> discovered = ConcurrentHashMap.newKeySet();
        Map<String, String> errors = new ConcurrentHashMap<>();
        Queue<UrlDepth> queue = new ConcurrentLinkedQueue<>();
        queue.add(new UrlDepth(seedUrl, 0));

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            while (!queue.isEmpty() && discovered.size() < MAX_URLS) {
                List<Future<?>> futures = new ArrayList<>();
                List<UrlDepth> batch = new ArrayList<>();
                while (!queue.isEmpty() && batch.size() < 10) {
                    batch.add(queue.poll());
                }
                for (UrlDepth ud : batch) {
                    if (!visited.add(ud.url())) continue;
                    if (ud.depth() > maxDepth) continue;
                    if (!scopeFilter.test(ud.url())) continue;

                    futures.add(pool.submit(() -> {
                        try {
                            var req = HttpRequest.newBuilder()
                                    .uri(URI.create(ud.url()))
                                    .timeout(Duration.ofSeconds(10))
                                    .GET()
                                    .build();
                            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                            discovered.add(ud.url());

                            if (resp.headers().firstValue("content-type").orElse("").contains("text/html")) {
                                Set<String> links = extractLinks(ud.url(), resp.body());
                                for (String link : links) {
                                    if (!visited.contains(link) && discovered.size() < MAX_URLS) {
                                        queue.add(new UrlDepth(link, ud.depth() + 1));
                                    }
                                }
                            }
                        } catch (Exception e) {
                            errors.put(ud.url(), e.getMessage());
                        }
                    }));
                }
                for (var f : futures) {
                    try { f.get(15, TimeUnit.SECONDS); } catch (Exception ignored) {}
                }
            }
        } finally {
            pool.shutdown();
        }
        return new CrawlResult(discovered, errors);
    }

    static Set<String> extractLinks(String baseUrl, String html) {
        Set<String> links = new LinkedHashSet<>();
        Matcher m = HREF.matcher(html);
        URI base;
        try { base = URI.create(baseUrl); } catch (Exception e) { return links; }
        while (m.find()) {
            String href = m.group(1).trim();
            if (href.startsWith("javascript:") || href.startsWith("mailto:") || href.startsWith("data:")) continue;
            try {
                URI resolved = base.resolve(href);
                String normalized = resolved.getScheme() + "://" + resolved.getHost()
                        + (resolved.getPort() > 0 ? ":" + resolved.getPort() : "")
                        + (resolved.getRawPath() != null ? resolved.getRawPath() : "/")
                        + (resolved.getRawQuery() != null ? "?" + resolved.getRawQuery() : "");
                links.add(normalized);
            } catch (Exception ignored) {}
        }
        return links;
    }

    private record UrlDepth(String url, int depth) {}
}
