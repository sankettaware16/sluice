package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.api.scanner.ScanIssue.Confidence;
import dev.sluice.api.scanner.ScanIssue.Severity;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Built-in passive scan checks. */
public final class PassiveChecks {
    private PassiveChecks() {}

    private static ScanIssue issue(String name, String detail, Severity sev, Confidence conf,
                                    String url, String remediation, String issueType) {
        return new ScanIssue(name, detail, sev, conf, url, null, List.of(), remediation, "", issueType);
    }

    /** Missing security-relevant HTTP headers. */
    static final class MissingSecurityHeaders implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            List<ScanIssue> issues = new ArrayList<>();
            String ct = resp.headers().first("Content-Type").orElse("");
            if (!ct.contains("text/html") && !ct.contains("application/xhtml")) return issues;

            if (resp.headers().first("Strict-Transport-Security").isEmpty()) {
                issues.add(issue("Missing Strict-Transport-Security header",
                        "The response does not include an HSTS header, allowing downgrade attacks.",
                        Severity.LOW, Confidence.CERTAIN, url,
                        "Add a Strict-Transport-Security header with a suitable max-age directive.",
                        "missing-hsts"));
            }
            if (resp.headers().first("Content-Security-Policy").isEmpty()) {
                issues.add(issue("Missing Content-Security-Policy header",
                        "The response does not include a CSP header, reducing defence against XSS.",
                        Severity.LOW, Confidence.CERTAIN, url,
                        "Add a Content-Security-Policy header with a restrictive policy.",
                        "missing-csp"));
            }
            if (resp.headers().first("X-Content-Type-Options").isEmpty()) {
                issues.add(issue("Missing X-Content-Type-Options header",
                        "The response does not include X-Content-Type-Options: nosniff.",
                        Severity.INFORMATION, Confidence.CERTAIN, url,
                        "Add X-Content-Type-Options: nosniff.",
                        "missing-xcto"));
            }
            if (resp.headers().first("Permissions-Policy").isEmpty()
                    && resp.headers().first("Feature-Policy").isEmpty()) {
                issues.add(issue("Missing Permissions-Policy header",
                        "No Permissions-Policy or Feature-Policy header restricts browser features.",
                        Severity.INFORMATION, Confidence.CERTAIN, url,
                        "Add a Permissions-Policy header to restrict powerful features.",
                        "missing-permissions-policy"));
            }
            return issues;
        }
    }

    /** Server version strings, stack traces, debug output. */
    static final class InformationDisclosure implements PassiveCheck {
        private static final Pattern STACK_TRACE = Pattern.compile(
                "(at \\w[\\w.]+\\(.+\\.java:\\d+\\)|Traceback \\(most recent|Fatal error:)", Pattern.CASE_INSENSITIVE);
        private static final Pattern SERVER_VERSION = Pattern.compile(
                "^(Apache|nginx|IIS|Jetty|Tomcat|Express|Kestrel)[/ ]\\d", Pattern.CASE_INSENSITIVE);
        private static final Pattern EMAIL = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
        private static final Pattern PRIVATE_IP = Pattern.compile(
                "(?:10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|172\\.(?:1[6-9]|2\\d|3[01])\\.\\d{1,3}\\.\\d{1,3}|192\\.168\\.\\d{1,3}\\.\\d{1,3})");

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            List<ScanIssue> issues = new ArrayList<>();

            String server = resp.headers().first("Server").orElse("");
            if (!server.isEmpty()) {
                Matcher m = SERVER_VERSION.matcher(server);
                if (m.find()) {
                    issues.add(issue("Server version disclosed",
                            "The Server header reveals: " + server,
                            Severity.INFORMATION, Confidence.CERTAIN, url,
                            "Remove or genericize the Server header.",
                            "server-version-disclosed"));
                }
            }

            String xPowered = resp.headers().first("X-Powered-By").orElse("");
            if (!xPowered.isEmpty()) {
                issues.add(issue("X-Powered-By header present",
                        "X-Powered-By reveals: " + xPowered,
                        Severity.INFORMATION, Confidence.CERTAIN, url,
                        "Remove the X-Powered-By header.",
                        "x-powered-by"));
            }

            String body = new String(resp.bodyUnsafe(), StandardCharsets.UTF_8);
            if (STACK_TRACE.matcher(body).find()) {
                issues.add(issue("Stack trace disclosed",
                        "The response body contains a stack trace or error dump.",
                        Severity.MEDIUM, Confidence.FIRM, url,
                        "Configure error handling to suppress stack traces in production.",
                        "stack-trace-disclosed"));
            }

            Matcher emailMatcher = EMAIL.matcher(body);
            if (emailMatcher.find()) {
                issues.add(issue("Email address disclosed",
                        "An email address was found in the response body: " + emailMatcher.group(),
                        Severity.INFORMATION, Confidence.FIRM, url,
                        "Review whether email addresses need to be exposed.",
                        "email-disclosed"));
            }

            Matcher ipMatcher = PRIVATE_IP.matcher(body);
            if (ipMatcher.find()) {
                issues.add(issue("Private IP address disclosed",
                        "A private IP address was found: " + ipMatcher.group(),
                        Severity.LOW, Confidence.FIRM, url,
                        "Remove internal IP addresses from responses.",
                        "private-ip-disclosed"));
            }

            return issues;
        }
    }

    /** Cookies without Secure, HttpOnly, or SameSite flags. */
    static final class InsecureCookies implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            List<ScanIssue> issues = new ArrayList<>();
            for (String sc : resp.headers().all("Set-Cookie")) {
                String lower = sc.toLowerCase(Locale.ROOT);
                String cookieName = sc.split("=")[0].trim();

                if (!lower.contains("secure")) {
                    issues.add(issue("Cookie without Secure flag: " + cookieName,
                            "The cookie '" + cookieName + "' is set without the Secure flag.",
                            Severity.LOW, Confidence.CERTAIN, url,
                            "Add the Secure flag to the Set-Cookie header.",
                            "cookie-no-secure"));
                }
                if (!lower.contains("httponly")) {
                    issues.add(issue("Cookie without HttpOnly flag: " + cookieName,
                            "The cookie '" + cookieName + "' is accessible to client-side scripts.",
                            Severity.LOW, Confidence.CERTAIN, url,
                            "Add the HttpOnly flag to the Set-Cookie header.",
                            "cookie-no-httponly"));
                }
                if (!lower.contains("samesite")) {
                    issues.add(issue("Cookie without SameSite attribute: " + cookieName,
                            "The cookie '" + cookieName + "' has no SameSite attribute.",
                            Severity.INFORMATION, Confidence.CERTAIN, url,
                            "Set SameSite=Lax or SameSite=Strict.",
                            "cookie-no-samesite"));
                }
            }
            return issues;
        }
    }

    /** HTTP resources loaded on HTTPS pages. */
    static final class MixedContent implements PassiveCheck {
        private static final Pattern HTTP_SRC = Pattern.compile(
                "(?:src|href|action)\\s*=\\s*[\"']http://", Pattern.CASE_INSENSITIVE);

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            if (!url.startsWith("https://")) return List.of();
            String body = new String(resp.bodyUnsafe(), StandardCharsets.UTF_8);
            if (HTTP_SRC.matcher(body).find()) {
                return List.of(issue("Mixed content",
                        "An HTTPS page loads resources over plain HTTP.",
                        Severity.LOW, Confidence.FIRM, url,
                        "Use HTTPS for all embedded resources.",
                        "mixed-content"));
            }
            return List.of();
        }
    }

    /** Sensitive data patterns in responses: credit cards, SSNs, API keys. */
    static final class SensitiveDataExposure implements PassiveCheck {
        private static final Pattern CC = Pattern.compile("\\b(?:4\\d{15}|5[1-5]\\d{14}|3[47]\\d{13}|6(?:011|5\\d{2})\\d{12})\\b");
        private static final Pattern SSN = Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b");
        private static final Pattern API_KEY = Pattern.compile(
                "(?:api[_-]?key|apikey|secret|token|password|passwd|authorization)\\s*[=:]\\s*[\"']?[A-Za-z0-9/+_\\-]{16,}",
                Pattern.CASE_INSENSITIVE);

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            List<ScanIssue> issues = new ArrayList<>();
            String body = new String(resp.bodyUnsafe(), StandardCharsets.UTF_8);

            if (CC.matcher(body).find()) {
                issues.add(issue("Credit card number in response",
                        "The response body appears to contain a credit card number.",
                        Severity.HIGH, Confidence.TENTATIVE, url,
                        "Mask sensitive card data in API responses.",
                        "credit-card-exposed"));
            }
            if (SSN.matcher(body).find()) {
                issues.add(issue("Social security number pattern in response",
                        "The response body contains a pattern matching an SSN.",
                        Severity.HIGH, Confidence.TENTATIVE, url,
                        "Remove or mask SSNs from responses.",
                        "ssn-exposed"));
            }
            if (API_KEY.matcher(body).find()) {
                issues.add(issue("Possible API key or secret in response",
                        "A key/secret pattern was found in the response body.",
                        Severity.MEDIUM, Confidence.TENTATIVE, url,
                        "Do not expose API keys or secrets in responses.",
                        "api-key-exposed"));
            }
            return issues;
        }
    }

    /** X-Content-Type-Options missing on script/style resources. */
    static final class ContentTypeSniffing implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String ct = resp.headers().first("Content-Type").orElse("");
            if (!ct.contains("javascript") && !ct.contains("text/css")) return List.of();
            if (resp.headers().first("X-Content-Type-Options").isPresent()) return List.of();
            return List.of(issue("Content type sniffing risk on script/style",
                    "A script or stylesheet resource lacks X-Content-Type-Options: nosniff.",
                    Severity.LOW, Confidence.CERTAIN, url,
                    "Add X-Content-Type-Options: nosniff to script and style responses.",
                    "content-type-sniffing"));
        }
    }

    /** Missing X-Frame-Options or frame-ancestors in CSP. */
    static final class ClickjackingProtection implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String ct = resp.headers().first("Content-Type").orElse("");
            if (!ct.contains("text/html")) return List.of();
            boolean hasXfo = resp.headers().first("X-Frame-Options").isPresent();
            String csp = resp.headers().first("Content-Security-Policy").orElse("");
            boolean hasFrameAncestors = csp.contains("frame-ancestors");
            if (hasXfo || hasFrameAncestors) return List.of();
            return List.of(issue("Clickjacking: no frame protection",
                    "No X-Frame-Options or frame-ancestors CSP directive was found.",
                    Severity.MEDIUM, Confidence.CERTAIN, url,
                    "Add X-Frame-Options: DENY or a frame-ancestors CSP directive.",
                    "clickjacking-no-protection"));
        }
    }

    /** Overly permissive CORS headers. */
    static final class CorsPolicy implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String acao = resp.headers().first("Access-Control-Allow-Origin").orElse("");
            if (acao.isEmpty()) return List.of();
            List<ScanIssue> issues = new ArrayList<>();
            if ("*".equals(acao)) {
                issues.add(issue("Wildcard CORS origin",
                        "Access-Control-Allow-Origin is set to * which allows any origin.",
                        Severity.LOW, Confidence.CERTAIN, url,
                        "Restrict CORS to trusted origins.",
                        "cors-wildcard"));
            }
            String origin = req.headers().first("Origin").orElse("");
            if (!origin.isEmpty() && acao.equals(origin)) {
                String acac = resp.headers().first("Access-Control-Allow-Credentials").orElse("");
                if ("true".equalsIgnoreCase(acac)) {
                    issues.add(issue("CORS origin reflection with credentials",
                            "The server reflects the Origin header and allows credentials.",
                            Severity.HIGH, Confidence.FIRM, url,
                            "Do not reflect arbitrary origins when Allow-Credentials is true.",
                            "cors-origin-reflection"));
                }
            }
            return issues;
        }
    }
}
