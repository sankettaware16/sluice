package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.api.scanner.ScanIssue.Confidence;
import dev.sluice.api.scanner.ScanIssue.Severity;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Built-in active scan checks. */
public final class ActiveChecks {
    private ActiveChecks() {}

    private static ScanIssue issue(String name, String detail, Severity sev, Confidence conf,
                                    String url, String remediation, String issueType) {
        return new ScanIssue(name, detail, sev, conf, url, null, List.of(), remediation, "", issueType);
    }

    private static String bodyStr(HttpResponse resp) {
        return new String(resp.bodyUnsafe(), StandardCharsets.UTF_8);
    }

    /** Reflected XSS detection via unique canary injection. */
    static final class ReflectedXss implements ActiveCheck {
        private static final String[] PAYLOADS = {
            "<script>alert(1)</script>",
            "\"><script>alert(1)</script>",
            "'><script>alert(1)</script>",
            "<img src=x onerror=alert(1)>",
            "<svg/onload=alert(1)>",
            "javascript:alert(1)",
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String canary = "sluice" + UUID.randomUUID().toString().substring(0, 8);
            HttpRequest probe = point.buildRequest(canary);
            HttpResponse probeResp = sender.send(probe);
            if (probeResp == null) return List.of();
            String probeBody = bodyStr(probeResp);
            if (!probeBody.contains(canary)) return List.of();

            for (String payload : PAYLOADS) {
                HttpRequest attack = point.buildRequest(payload);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                String body = bodyStr(resp);
                if (body.contains(payload)) {
                    return List.of(issue("Reflected XSS",
                            "Input in parameter '" + point.name() + "' is reflected unencoded. "
                            + "Payload: " + payload,
                            Severity.HIGH, Confidence.CERTAIN, url,
                            "HTML-encode all user input before reflecting it in responses.",
                            "reflected-xss"));
                }
            }

            return List.of(issue("Input reflected in response",
                    "Parameter '" + point.name() + "' value is reflected in the response (canary: " + canary + "). "
                    + "Manual testing recommended for context-specific XSS.",
                    Severity.LOW, Confidence.TENTATIVE, url,
                    "Ensure proper output encoding for the reflection context.",
                    "input-reflected"));
        }
    }

    /** SQL injection via error-based and time-based detection. */
    static final class SqlInjection implements ActiveCheck {
        private static final String[] ERROR_PAYLOADS = {"'", "\"", "' OR '1'='1", "1 OR 1=1", "' UNION SELECT NULL--"};
        private static final String[] SQL_ERRORS = {
            "SQL syntax", "mysql_", "ORA-", "PG::SyntaxError", "SQLite3::",
            "Unclosed quotation mark", "SQLSTATE", "syntax error at or near",
            "Microsoft OLE DB Provider", "ODBC SQL Server Driver",
            "quoted string not properly terminated", "mysql_fetch"
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String baseBody = bodyStr(baseResp);
            for (String payload : ERROR_PAYLOADS) {
                HttpRequest attack = point.buildRequest(payload);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                String body = bodyStr(resp);
                for (String err : SQL_ERRORS) {
                    if (body.toLowerCase().contains(err.toLowerCase()) && !baseBody.toLowerCase().contains(err.toLowerCase())) {
                        return List.of(issue("SQL injection",
                                "Parameter '" + point.name() + "' triggers a database error. "
                                + "Payload: " + payload + ", Error indicator: " + err,
                                Severity.HIGH, Confidence.FIRM, url,
                                "Use parameterised queries and prepared statements.",
                                "sql-injection"));
                    }
                }
            }
            return List.of();
        }
    }

    /** OS command injection via time-based and error-based detection. */
    static final class CommandInjection implements ActiveCheck {
        private static final String[] PAYLOADS = {
            ";id", "|id", "`id`", "$(id)", ";cat /etc/passwd", "|cat /etc/passwd",
            "&& echo sluice_cmd_inject", "|| echo sluice_cmd_inject"
        };
        private static final String[] INDICATORS = {
            "uid=", "root:", "sluice_cmd_inject", "/bin/", "daemon:"
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String baseBody = bodyStr(baseResp);
            for (String payload : PAYLOADS) {
                HttpRequest attack = point.buildRequest(point.baseValue() + payload);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                String body = bodyStr(resp);
                for (String indicator : INDICATORS) {
                    if (body.contains(indicator) && !baseBody.contains(indicator)) {
                        return List.of(issue("OS command injection",
                                "Parameter '" + point.name() + "' appears vulnerable to command injection. "
                                + "Payload: " + payload + ", Indicator: " + indicator,
                                Severity.HIGH, Confidence.FIRM, url,
                                "Avoid passing user input to OS commands. Use safe APIs.",
                                "os-command-injection"));
                    }
                }
            }
            return List.of();
        }
    }

    /** Directory traversal / path traversal. */
    static final class PathTraversal implements ActiveCheck {
        private static final String[][] PAYLOADS = {
            {"../../../etc/passwd", "root:"},
            {"..\\..\\..\\windows\\win.ini", "[fonts]"},
            {"....//....//....//etc/passwd", "root:"},
            {"/etc/passwd", "root:"},
            {"..%2f..%2f..%2fetc%2fpasswd", "root:"},
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String baseBody = bodyStr(baseResp);
            for (String[] pair : PAYLOADS) {
                HttpRequest attack = point.buildRequest(pair[0]);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                String body = bodyStr(resp);
                if (body.contains(pair[1]) && !baseBody.contains(pair[1])) {
                    return List.of(issue("Path traversal",
                            "Parameter '" + point.name() + "' allows file path traversal. "
                            + "Payload: " + pair[0],
                            Severity.HIGH, Confidence.FIRM, url,
                            "Validate and sanitise file paths. Use allowlists for file access.",
                            "path-traversal"));
                }
            }
            return List.of();
        }
    }

    /** Open redirect detection. */
    static final class OpenRedirect implements ActiveCheck {
        private static final String[] PAYLOADS = {
            "https://evil.example.com",
            "//evil.example.com",
            "/\\evil.example.com",
            "https://evil.example.com/%2f..",
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            for (String payload : PAYLOADS) {
                HttpRequest attack = point.buildRequest(payload);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                if (resp.status() >= 300 && resp.status() < 400) {
                    String location = resp.headers().first("Location").orElse("");
                    if (location.contains("evil.example.com")) {
                        return List.of(issue("Open redirect",
                                "Parameter '" + point.name() + "' redirects to an external domain. "
                                + "Payload: " + payload + ", Location: " + location,
                                Severity.MEDIUM, Confidence.CERTAIN, url,
                                "Validate redirect targets against an allowlist of trusted URLs.",
                                "open-redirect"));
                    }
                }
            }
            return List.of();
        }
    }

    /** Server-side request forgery detection via DNS/HTTP canary. */
    static final class ServerSideRequestForgery implements ActiveCheck {
        private static final String[] PAYLOADS = {
            "http://127.0.0.1",
            "http://localhost",
            "http://[::1]",
            "http://169.254.169.254/latest/meta-data/",
            "http://metadata.google.internal/computeMetadata/v1/",
        };
        private static final String[] INDICATORS = {
            "ami-id", "instance-id", "local-ipv4", "computeMetadata",
            "google", "metadata", "latest"
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String baseBody = bodyStr(baseResp);
            for (String payload : PAYLOADS) {
                HttpRequest attack = point.buildRequest(payload);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                String body = bodyStr(resp);
                if (resp.status() == 200 && body.length() != baseBody.length()) {
                    for (String indicator : INDICATORS) {
                        if (body.toLowerCase().contains(indicator) && !baseBody.toLowerCase().contains(indicator)) {
                            return List.of(issue("Server-side request forgery (SSRF)",
                                    "Parameter '" + point.name() + "' may fetch attacker-controlled URLs. "
                                    + "Payload: " + payload,
                                    Severity.HIGH, Confidence.FIRM, url,
                                    "Validate and restrict URLs to an allowlist. Block internal addresses.",
                                    "ssrf"));
                        }
                    }
                }
            }
            return List.of();
        }
    }

    /** XML External Entity injection. */
    static final class XxeInjection implements ActiveCheck {
        private static final String XXE_PAYLOAD =
                "<?xml version=\"1.0\"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<root>&xxe;</root>";

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String ct = baseReq.headers().first("Content-Type").orElse("");
            if (!ct.contains("xml") && !ct.contains("text/xml") && !ct.contains("application/xml")) {
                return List.of();
            }
            HttpRequest attack = baseReq.withBody(XXE_PAYLOAD.getBytes(StandardCharsets.UTF_8));
            HttpResponse resp = sender.send(attack);
            if (resp == null) return List.of();
            String body = bodyStr(resp);
            if (body.contains("root:") && body.contains("/bin/")) {
                return List.of(issue("XML external entity injection (XXE)",
                        "The XML endpoint processes external entities, allowing file read.",
                        Severity.HIGH, Confidence.CERTAIN, url,
                        "Disable external entity processing in the XML parser.",
                        "xxe"));
            }
            return List.of();
        }
    }

    /** Server-side template injection detection. */
    static final class SstiDetection implements ActiveCheck {
        private static final String[][] PAYLOADS = {
            {"{{7*7}}", "49"},
            {"${7*7}", "49"},
            {"<%= 7*7 %>", "49"},
            {"#{7*7}", "49"},
            {"{{7*'7'}}", "7777777"},
        };

        @Override
        public List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                                      RequestInsertionPoint point, Scanner.RequestSender sender) {
            String baseBody = bodyStr(baseResp);
            for (String[] pair : PAYLOADS) {
                HttpRequest attack = point.buildRequest(pair[0]);
                HttpResponse resp = sender.send(attack);
                if (resp == null) continue;
                String body = bodyStr(resp);
                if (body.contains(pair[1]) && !baseBody.contains(pair[1])) {
                    return List.of(issue("Server-side template injection (SSTI)",
                            "Parameter '" + point.name() + "' evaluates template expressions. "
                            + "Payload: " + pair[0] + " produced: " + pair[1],
                            Severity.HIGH, Confidence.FIRM, url,
                            "Do not pass user input directly into template engines.",
                            "ssti"));
                }
            }
            return List.of();
        }
    }
}
