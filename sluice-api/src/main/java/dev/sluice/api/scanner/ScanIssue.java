package dev.sluice.api.scanner;

import dev.sluice.api.http.HttpRequestResponse;
import dev.sluice.api.http.HttpService;
import java.util.List;

/** A discovered vulnerability or informational finding. */
public record ScanIssue(
    String name,
    String detail,
    Severity severity,
    Confidence confidence,
    String url,
    HttpService service,
    List<HttpRequestResponse> evidence,
    String remediation,
    String background,
    String issueType
) {
    public enum Severity { HIGH, MEDIUM, LOW, INFORMATION }
    public enum Confidence { CERTAIN, FIRM, TENTATIVE }
}
