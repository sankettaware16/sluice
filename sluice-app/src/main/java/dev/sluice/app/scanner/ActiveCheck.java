package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.util.List;

/** An active check sends modified requests to probe for vulnerabilities. */
public interface ActiveCheck {
    List<ScanIssue> check(HttpRequest baseReq, HttpResponse baseResp, String url,
                          RequestInsertionPoint point, Scanner.RequestSender sender);
}
