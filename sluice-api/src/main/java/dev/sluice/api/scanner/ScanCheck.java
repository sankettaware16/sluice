package dev.sluice.api.scanner;

import dev.sluice.api.http.HttpRequestResponse;
import java.util.List;

/** Custom scan check registered by extensions. */
public interface ScanCheck {
    /** Passive check on a completed exchange. Return any issues found. */
    List<ScanIssue> passiveCheck(HttpRequestResponse baseRequestResponse);

    /** Active check: given a base request/response and an insertion point, send modified requests and return issues. */
    List<ScanIssue> activeCheck(HttpRequestResponse baseRequestResponse, InsertionPoint insertionPoint);
}
