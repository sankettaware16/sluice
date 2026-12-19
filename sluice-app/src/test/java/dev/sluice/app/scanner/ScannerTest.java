package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScannerTest {

    private static HttpRequest get(String target, List<HttpHeaders.Header> headers) {
        return new HttpRequest("GET", target, Protocol.HTTP_1_1, new HttpHeaders(headers), new byte[0], false);
    }

    private static HttpResponse resp(int status, List<HttpHeaders.Header> headers, String body) {
        return new HttpResponse(status, "OK", Protocol.HTTP_1_1, new HttpHeaders(headers),
                body.getBytes(StandardCharsets.UTF_8), false);
    }

    @Test void passiveScanDetectsMissingHeaders() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/", List.of(new HttpHeaders.Header("Host", "example.com")));
        HttpResponse resp = resp(200, List.of(new HttpHeaders.Header("Content-Type", "text/html")), "<html></html>");
        List<ScanIssue> issues = scanner.passiveScan(req, resp, "https://example.com/");
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("Strict-Transport-Security")));
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("Content-Security-Policy")));
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("X-Content-Type-Options")));
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("frame protection")));
    }

    @Test void passiveScanDetectsInsecureCookies() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/", List.of(new HttpHeaders.Header("Host", "example.com")));
        HttpResponse resp = resp(200,
                List.of(new HttpHeaders.Header("Content-Type", "text/html"),
                        new HttpHeaders.Header("Set-Cookie", "session=abc123; Path=/")),
                "<html></html>");
        List<ScanIssue> issues = scanner.passiveScan(req, resp, "https://example.com/");
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("Secure flag")));
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("HttpOnly flag")));
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("SameSite")));
    }

    @Test void passiveScanDetectsStackTrace() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/error", List.of(new HttpHeaders.Header("Host", "example.com")));
        HttpResponse resp = resp(500, List.of(new HttpHeaders.Header("Content-Type", "text/html")),
                "<html>at com.example.Foo(Bar.java:42)</html>");
        List<ScanIssue> issues = scanner.passiveScan(req, resp, "https://example.com/error");
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("Stack trace")));
    }

    @Test void passiveScanDetectsCorsWildcard() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/api", List.of(new HttpHeaders.Header("Host", "api.example.com")));
        HttpResponse resp = resp(200,
                List.of(new HttpHeaders.Header("Content-Type", "application/json"),
                        new HttpHeaders.Header("Access-Control-Allow-Origin", "*")),
                "{}");
        List<ScanIssue> issues = scanner.passiveScan(req, resp, "https://api.example.com/api");
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("Wildcard CORS")));
    }

    @Test void passiveScanDetectsSensitiveData() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/data", List.of(new HttpHeaders.Header("Host", "example.com")));
        HttpResponse resp = resp(200, List.of(new HttpHeaders.Header("Content-Type", "text/html")),
                "<html>Your SSN is 123-45-6789</html>");
        List<ScanIssue> issues = scanner.passiveScan(req, resp, "https://example.com/data");
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("Social security number")));
    }

    @Test void insertionPointsExtractedFromUrlParams() {
        HttpRequest req = get("/search?q=test&page=1",
                List.of(new HttpHeaders.Header("Host", "example.com")));
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        assertTrue(points.stream().anyMatch(p -> p.name().equals("q") && p.baseValue().equals("test")));
        assertTrue(points.stream().anyMatch(p -> p.name().equals("page") && p.baseValue().equals("1")));
    }

    @Test void insertionPointsExtractedFromBodyParams() {
        HttpRequest req = new HttpRequest("POST", "/login", Protocol.HTTP_1_1,
                new HttpHeaders(List.of(
                        new HttpHeaders.Header("Host", "example.com"),
                        new HttpHeaders.Header("Content-Type", "application/x-www-form-urlencoded"))),
                "username=admin&password=secret".getBytes(StandardCharsets.UTF_8), false);
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        assertTrue(points.stream().anyMatch(p -> p.name().equals("username") && p.baseValue().equals("admin")));
        assertTrue(points.stream().anyMatch(p -> p.name().equals("password") && p.baseValue().equals("secret")));
    }

    @Test void insertionPointsExtractedFromCookies() {
        HttpRequest req = get("/",
                List.of(new HttpHeaders.Header("Host", "example.com"),
                        new HttpHeaders.Header("Cookie", "sid=abc123; lang=en")));
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        assertTrue(points.stream().anyMatch(p -> p.name().equals("sid") && p.baseValue().equals("abc123")));
        assertTrue(points.stream().anyMatch(p -> p.name().equals("lang") && p.baseValue().equals("en")));
    }

    @Test void insertionPointBuildRequestReplacesUrlParam() {
        HttpRequest req = get("/search?q=test",
                List.of(new HttpHeaders.Header("Host", "example.com")));
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        RequestInsertionPoint qParam = points.stream().filter(p -> p.name().equals("q")).findFirst().orElseThrow();
        HttpRequest modified = qParam.buildRequest("payload");
        assertTrue(modified.target().contains("q=payload"));
        assertFalse(modified.target().contains("q=test"));
    }

    @Test void reportGeneratorWritesHtml() throws Exception {
        List<ScanIssue> issues = List.of(
                new ScanIssue("Test XSS", "Found XSS", ScanIssue.Severity.HIGH, ScanIssue.Confidence.CERTAIN,
                        "https://example.com", null, List.of(), "Fix it", "", "xss"));
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("report", ".html");
        ReportGenerator.writeHtml(issues, tmp);
        String html = java.nio.file.Files.readString(tmp);
        assertTrue(html.contains("Sluice Scan Report"));
        assertTrue(html.contains("Test XSS"));
        assertTrue(html.contains("HIGH"));
        java.nio.file.Files.delete(tmp);
    }

    @Test void reportGeneratorWritesXml() throws Exception {
        List<ScanIssue> issues = List.of(
                new ScanIssue("Test SQLi", "SQL injection found", ScanIssue.Severity.HIGH, ScanIssue.Confidence.FIRM,
                        "https://example.com", null, List.of(), "Use prepared statements", "", "sqli"));
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("report", ".xml");
        ReportGenerator.writeXml(issues, tmp);
        String xml = java.nio.file.Files.readString(tmp);
        assertTrue(xml.contains("<name>Test SQLi</name>"));
        assertTrue(xml.contains("<severity>HIGH</severity>"));
        assertTrue(xml.contains("generator=\"Sluice\""));
        java.nio.file.Files.delete(tmp);
    }

    @Test void activeScanReflectedXssDetectsReflection() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/search?q=test",
                List.of(new HttpHeaders.Header("Host", "example.com")));
        HttpResponse baseResp = resp(200, List.of(new HttpHeaders.Header("Content-Type", "text/html")),
                "<html>Results for: test</html>");

        // Simulated sender that reflects the q parameter in the response body
        Scanner.RequestSender sender = request -> {
            String target = request.target();
            int qi = target.indexOf("q=");
            String val = qi >= 0 ? java.net.URLDecoder.decode(
                    target.substring(qi + 2).split("&")[0], StandardCharsets.UTF_8) : "";
            return resp(200, List.of(new HttpHeaders.Header("Content-Type", "text/html")),
                    "<html>Results for: " + val + "</html>");
        };

        List<ScanIssue> issues = scanner.activeScan(req, baseResp, "https://example.com/search?q=test", sender);
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("XSS") || i.name().contains("reflected")),
                "Should detect reflected XSS or reflected input");
    }

    @Test void activeScanSqlInjectionDetectsDbError() {
        Scanner scanner = new Scanner();
        HttpRequest req = get("/user?id=1",
                List.of(new HttpHeaders.Header("Host", "example.com")));
        HttpResponse baseResp = resp(200, List.of(new HttpHeaders.Header("Content-Type", "text/html")),
                "<html>User: John</html>");

        Scanner.RequestSender sender = request -> {
            String target = request.target();
            if (target.contains("'") || target.contains("UNION")) {
                return resp(500, List.of(new HttpHeaders.Header("Content-Type", "text/html")),
                        "<html>Error: You have an error in your SQL syntax near</html>");
            }
            return baseResp;
        };

        List<ScanIssue> issues = scanner.activeScan(req, baseResp, "https://example.com/user?id=1", sender);
        assertTrue(issues.stream().anyMatch(i -> i.name().contains("SQL injection")));
    }

    @Test void insertionPointEntireBody() {
        HttpRequest req = new HttpRequest("POST", "/api", Protocol.HTTP_1_1,
                new HttpHeaders(List.of(
                        new HttpHeaders.Header("Host", "example.com"),
                        new HttpHeaders.Header("Content-Type", "text/plain"))),
                "original body".getBytes(StandardCharsets.UTF_8), false);
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        assertTrue(points.stream().anyMatch(p -> p.type() == dev.sluice.api.scanner.InsertionPoint.Type.ENTIRE_BODY));
        RequestInsertionPoint bodyPoint = points.stream()
                .filter(p -> p.type() == dev.sluice.api.scanner.InsertionPoint.Type.ENTIRE_BODY)
                .findFirst().orElseThrow();
        HttpRequest modified = bodyPoint.buildRequest("injected");
        assertEquals("injected", new String(modified.bodyUnsafe(), StandardCharsets.UTF_8));
    }

    @Test void insertionPointUrlFolder() {
        HttpRequest req = get("/api/v1/users",
                List.of(new HttpHeaders.Header("Host", "example.com")));
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        assertTrue(points.stream().anyMatch(p -> p.type() == dev.sluice.api.scanner.InsertionPoint.Type.URL_FOLDER));
    }

    @Test void insertionPointXmlAttribute() {
        HttpRequest req = new HttpRequest("POST", "/api", Protocol.HTTP_1_1,
                new HttpHeaders(List.of(
                        new HttpHeaders.Header("Host", "example.com"),
                        new HttpHeaders.Header("Content-Type", "application/xml"))),
                "<root name=\"test\" id=\"123\"/>".getBytes(StandardCharsets.UTF_8), false);
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(req);
        assertTrue(points.stream().anyMatch(p -> p.type() == dev.sluice.api.scanner.InsertionPoint.Type.XML_ATTRIBUTE
                && p.name().equals("name")));
    }

    @Test void scanIssueStorePersistence() throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempFile("scan-persist", ".db");
        java.nio.file.Files.delete(tmp);
        try (var store = dev.sluice.core.store.ProjectStore.open(tmp)) {
            var row = new dev.sluice.core.store.ProjectStore.ScanIssueRow(
                    0, "https://example.com", "XSS", "HIGH", "CERTAIN",
                    "Found reflected XSS", "Encode output", "xss", null);
            long id = store.insertScanIssue(row);
            assertTrue(id > 0);
            var issues = store.listScanIssues();
            assertEquals(1, issues.size());
            assertEquals("XSS", issues.get(0).name());
        } finally {
            java.nio.file.Files.deleteIfExists(tmp);
        }
    }
}
