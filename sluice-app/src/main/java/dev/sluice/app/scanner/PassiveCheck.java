package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.util.List;

/** A passive check examines traffic without sending additional requests. */
public interface PassiveCheck {
    List<ScanIssue> check(HttpRequest req, HttpResponse resp, String url);
}
