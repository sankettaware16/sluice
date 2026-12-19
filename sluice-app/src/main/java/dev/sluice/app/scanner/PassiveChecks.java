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

    /** CSP quality analysis (depth beyond missing-CSP). */
    static final class CspQuality implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String csp = resp.headers().first("Content-Security-Policy").orElse("");
            if (csp.isEmpty()) return List.of();
            List<ScanIssue> issues = new ArrayList<>();

            if (csp.contains("'unsafe-inline'")) {
                issues.add(issue("CSP allows unsafe-inline",
                        "The Content-Security-Policy includes 'unsafe-inline', which negates most XSS protection.",
                        Severity.MEDIUM, Confidence.CERTAIN, url,
                        "Remove 'unsafe-inline' and use nonce- or hash-based script allowlisting.",
                        "csp-unsafe-inline"));
            }
            if (csp.contains("'unsafe-eval'")) {
                issues.add(issue("CSP allows unsafe-eval",
                        "The Content-Security-Policy includes 'unsafe-eval', permitting eval() and similar dynamic code.",
                        Severity.MEDIUM, Confidence.CERTAIN, url,
                        "Remove 'unsafe-eval' and refactor code to avoid eval().",
                        "csp-unsafe-eval"));
            }
            String[] directives = csp.split(";");
            for (String directive : directives) {
                String trimmed = directive.trim();
                if (trimmed.startsWith("script-src") && trimmed.contains("data:")) {
                    issues.add(issue("CSP script-src allows data: URIs",
                            "The script-src directive includes 'data:', enabling inline script injection.",
                            Severity.MEDIUM, Confidence.CERTAIN, url,
                            "Remove 'data:' from script-src.",
                            "csp-script-data"));
                }
                if (trimmed.contains(" * ") || trimmed.endsWith(" *") || trimmed.contains(" *.")) {
                    if (!trimmed.startsWith("report-")) {
                        issues.add(issue("CSP directive contains wildcard",
                                "A CSP directive uses a wildcard: " + trimmed.trim(),
                                Severity.LOW, Confidence.CERTAIN, url,
                                "Replace wildcards with specific origins.",
                                "csp-wildcard"));
                        break;
                    }
                }
            }
            if (!csp.contains("default-src")) {
                issues.add(issue("CSP missing default-src",
                        "The Content-Security-Policy does not include a default-src fallback directive.",
                        Severity.LOW, Confidence.CERTAIN, url,
                        "Add a default-src directive as a fallback for resource types not explicitly listed.",
                        "csp-no-default-src"));
            }
            if (csp.contains("object-src") && !csp.contains("object-src 'none'")) {
                issues.add(issue("CSP object-src is not 'none'",
                        "The object-src directive allows plugin content (Flash, Java applets).",
                        Severity.LOW, Confidence.FIRM, url,
                        "Set object-src to 'none' to block plugin-based attacks.",
                        "csp-object-src"));
            }
            return issues;
        }
    }

    /** Missing or weak Referrer-Policy. */
    static final class ReferrerPolicy implements PassiveCheck {
        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String ct = resp.headers().first("Content-Type").orElse("");
            if (!ct.contains("text/html")) return List.of();
            String rp = resp.headers().first("Referrer-Policy").orElse("");
            if (rp.isEmpty()) {
                return List.of(issue("Missing Referrer-Policy header",
                        "The response does not set a Referrer-Policy, allowing the full URL (including query parameters) to be sent as a referrer.",
                        Severity.LOW, Confidence.CERTAIN, url,
                        "Add a Referrer-Policy header such as 'strict-origin-when-cross-origin' or 'no-referrer'.",
                        "missing-referrer-policy"));
            }
            if (rp.contains("unsafe-url") || rp.contains("no-referrer-when-downgrade")) {
                return List.of(issue("Weak Referrer-Policy: " + rp,
                        "The Referrer-Policy '" + rp + "' may leak sensitive URL paths and query parameters to external sites.",
                        Severity.LOW, Confidence.CERTAIN, url,
                        "Use a stricter policy such as 'strict-origin-when-cross-origin' or 'no-referrer'.",
                        "weak-referrer-policy"));
            }
            return List.of();
        }
    }

    /** Sensitive endpoint responses that may be cached. */
    static final class CacheableSensitiveResponse implements PassiveCheck {
        private static final Pattern SENSITIVE_PATH = Pattern.compile(
                "(?i)(?:login|logout|signin|signup|register|account|profile|password|reset|api/user|api/me|admin|dashboard|checkout|payment)");

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            boolean sensitive = SENSITIVE_PATH.matcher(url).find()
                    || req.headers().first("Authorization").isPresent();
            if (!sensitive) return List.of();
            String cc = resp.headers().first("Cache-Control").orElse("");
            if (cc.toLowerCase(Locale.ROOT).contains("no-store")) return List.of();
            return List.of(issue("Cacheable sensitive response",
                    "A response from a sensitive endpoint (" + url + ") does not include Cache-Control: no-store. "
                    + "Current Cache-Control: " + (cc.isEmpty() ? "(absent)" : cc),
                    Severity.LOW, Confidence.FIRM, url,
                    "Add Cache-Control: no-store to responses containing sensitive data.",
                    "cacheable-sensitive"));
        }
    }

    /** External scripts/styles without subresource integrity attributes. */
    static final class SubresourceIntegrity implements PassiveCheck {
        private static final Pattern EXTERNAL_SCRIPT = Pattern.compile(
                "<script[^>]+src\\s*=\\s*[\"'](https?://[^\"']+)[\"'][^>]*>", Pattern.CASE_INSENSITIVE);
        private static final Pattern EXTERNAL_LINK = Pattern.compile(
                "<link[^>]+href\\s*=\\s*[\"'](https?://[^\"']+)[\"'][^>]*>", Pattern.CASE_INSENSITIVE);
        private static final Pattern INTEGRITY_ATTR = Pattern.compile("integrity\\s*=", Pattern.CASE_INSENSITIVE);

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String ct = resp.headers().first("Content-Type").orElse("");
            if (!ct.contains("text/html")) return List.of();
            String body = new String(resp.bodyUnsafe(), java.nio.charset.StandardCharsets.UTF_8);
            List<ScanIssue> issues = new ArrayList<>();

            checkTags(EXTERNAL_SCRIPT, body, "script", url, issues);
            checkTags(EXTERNAL_LINK, body, "stylesheet", url, issues);
            return issues;
        }

        private void checkTags(Pattern tagPattern, String body, String type, String url, List<ScanIssue> issues) {
            Matcher m = tagPattern.matcher(body);
            while (m.find()) {
                String fullTag = m.group(0);
                if (!INTEGRITY_ATTR.matcher(fullTag).find()) {
                    String src = m.group(1);
                    issues.add(issue("External " + type + " without Subresource Integrity",
                            "An external " + type + " at " + src + " does not have an integrity attribute. "
                            + "If the CDN is compromised, malicious code could be injected.",
                            Severity.LOW, Confidence.CERTAIN, url,
                            "Add integrity and crossorigin attributes to external script and link tags.",
                            "missing-sri"));
                    break;
                }
            }
        }
    }

    /** JWT tokens exposed in responses. */
    static final class JwtInResponse implements PassiveCheck {
        private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{10,}\\.eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}");

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            List<ScanIssue> issues = new ArrayList<>();
            String body = new String(resp.bodyUnsafe(), java.nio.charset.StandardCharsets.UTF_8);
            if (JWT.matcher(body).find()) {
                issues.add(issue("JWT token in response body",
                        "A JSON Web Token was found in the response body. If this is an authentication token, "
                        + "it may be exposed to XSS or cached by intermediaries.",
                        Severity.LOW, Confidence.FIRM, url,
                        "Consider using HttpOnly cookies instead of returning JWTs in response bodies. Ensure HTTPS and no-store caching.",
                        "jwt-in-response"));
            }
            for (String sc : resp.headers().all("Set-Cookie")) {
                if (JWT.matcher(sc).find()) {
                    issues.add(issue("JWT token in Set-Cookie header",
                            "A Set-Cookie header contains a JWT token: " + sc.substring(0, Math.min(sc.length(), 60)) + "...",
                            Severity.INFORMATION, Confidence.FIRM, url,
                            "Ensure cookies containing JWTs have Secure, HttpOnly, and SameSite attributes.",
                            "jwt-in-cookie"));
                    break;
                }
            }
            return issues;
        }
    }

    /** Detect known vulnerable JavaScript library versions. */
    static final class VulnerableJsLibraries implements PassiveCheck {
        private record LibCheck(String name, Pattern pattern, int majorIdx, int minorIdx, int patchIdx,
                                int vulnMajor, int vulnMinor, int vulnPatch) {}

        private static final List<LibCheck> CHECKS = List.of(
            new LibCheck("jQuery", Pattern.compile("(?:jQuery\\s+v?|jquery[/.-])([0-9]+)\\.([0-9]+)\\.([0-9]+)"), 1, 2, 3, 3, 5, 0),
            new LibCheck("AngularJS 1.x", Pattern.compile("(?:angular(?:\\.min)?\\.js[^0-9]*|AngularJS\\s+v?)1\\.([0-9]+)\\.([0-9]+)"), -1, 1, 2, 1, 6, 0),
            new LibCheck("Bootstrap", Pattern.compile("(?:Bootstrap\\s+v?|bootstrap[/.-])([0-9]+)\\.([0-9]+)\\.([0-9]+)"), 1, 2, 3, 4, 3, 1),
            new LibCheck("lodash", Pattern.compile("(?:lodash[/.-])([0-9]+)\\.([0-9]+)\\.([0-9]+)"), 1, 2, 3, 4, 17, 19)
        );

        @Override
        public List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url) {
            String ct = resp.headers().first("Content-Type").orElse("");
            if (!ct.contains("javascript") && !ct.contains("text/html")) return List.of();
            String body = new String(resp.bodyUnsafe(), java.nio.charset.StandardCharsets.UTF_8);
            List<ScanIssue> issues = new ArrayList<>();

            for (LibCheck lib : CHECKS) {
                Matcher m = lib.pattern().matcher(body);
                if (m.find()) {
                    try {
                        int major, minor, patch;
                        if (lib.majorIdx() < 0) {
                            major = 1;
                            minor = Integer.parseInt(m.group(lib.minorIdx()));
                            patch = Integer.parseInt(m.group(lib.patchIdx()));
                        } else {
                            major = Integer.parseInt(m.group(lib.majorIdx()));
                            minor = Integer.parseInt(m.group(lib.minorIdx()));
                            patch = Integer.parseInt(m.group(lib.patchIdx()));
                        }
                        if (isOlder(major, minor, patch, lib.vulnMajor(), lib.vulnMinor(), lib.vulnPatch())) {
                            issues.add(issue("Vulnerable JavaScript library: " + lib.name() + " " + major + "." + minor + "." + patch,
                                    "The page includes " + lib.name() + " version " + major + "." + minor + "." + patch
                                    + " which is older than the minimum safe version " + lib.vulnMajor() + "." + lib.vulnMinor() + "." + lib.vulnPatch() + ".",
                                    Severity.MEDIUM, Confidence.CERTAIN, url,
                                    "Update " + lib.name() + " to the latest version.",
                                    "vulnerable-js-library"));
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
            return issues;
        }

        private static boolean isOlder(int maj, int min, int pat, int safeMaj, int safeMin, int safePat) {
            if (maj != safeMaj) return maj < safeMaj;
            if (min != safeMin) return min < safeMin;
            return pat < safePat;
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
