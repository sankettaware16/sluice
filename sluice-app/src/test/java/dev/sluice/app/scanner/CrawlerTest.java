package dev.sluice.app.scanner;

import org.junit.jupiter.api.Test;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CrawlerTest {

    @Test void extractLinksFromHtml() {
        String html = """
                <html>
                <a href="/about">About</a>
                <a href="https://example.com/contact">Contact</a>
                <img src="/images/logo.png">
                <form action="/login"></form>
                <a href="javascript:void(0)">Skip</a>
                <a href="mailto:test@test.com">Email</a>
                </html>
                """;
        Set<String> links = Crawler.extractLinks("https://example.com/page", html);
        assertTrue(links.contains("https://example.com/about"));
        assertTrue(links.contains("https://example.com/contact"));
        assertTrue(links.contains("https://example.com/images/logo.png"));
        assertTrue(links.contains("https://example.com/login"));
        assertFalse(links.stream().anyMatch(l -> l.contains("javascript:")));
        assertFalse(links.stream().anyMatch(l -> l.contains("mailto:")));
    }

    @Test void extractLinksResolvesRelative() {
        String html = "<a href=\"../other\">Other</a>";
        Set<String> links = Crawler.extractLinks("https://example.com/dir/page", html);
        assertTrue(links.contains("https://example.com/other"));
    }

    @Test void extractLinksHandlesEmptyHtml() {
        Set<String> links = Crawler.extractLinks("https://example.com/", "");
        assertTrue(links.isEmpty());
    }

    @Test void extractLinksDeduplicates() {
        String html = "<a href=\"/dup\">A</a><a href=\"/dup\">B</a>";
        Set<String> links = Crawler.extractLinks("https://example.com/", html);
        long count = links.stream().filter(l -> l.contains("/dup")).count();
        assertEquals(1, count);
    }
}
