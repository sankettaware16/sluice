package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Orchestrates passive and active scanning against traffic or targets. */
public final class Scanner {
    private final List<PassiveCheck> passiveChecks = new CopyOnWriteArrayList<>();
    private final List<ActiveCheck> activeChecks = new CopyOnWriteArrayList<>();
    private final List<ScanIssue> issues = new CopyOnWriteArrayList<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private volatile boolean running;
    private dev.sluice.app.collab.CollaboratorServer collaborator;

    public Scanner() {
        registerBuiltinChecks();
    }

    public Scanner(dev.sluice.app.collab.CollaboratorServer collaborator) {
        this.collaborator = collaborator;
        registerBuiltinChecks();
    }

    public void setCollaborator(dev.sluice.app.collab.CollaboratorServer collaborator) {
        this.collaborator = collaborator;
        activeChecks.add(new ActiveChecks.BlindXss(collaborator));
        activeChecks.add(new ActiveChecks.BlindSsrf(collaborator));
    }

    private void registerBuiltinChecks() {
        // Passive checks
        passiveChecks.add(new PassiveChecks.MissingSecurityHeaders());
        passiveChecks.add(new PassiveChecks.InformationDisclosure());
        passiveChecks.add(new PassiveChecks.InsecureCookies());
        passiveChecks.add(new PassiveChecks.MixedContent());
        passiveChecks.add(new PassiveChecks.SensitiveDataExposure());
        passiveChecks.add(new PassiveChecks.ContentTypeSniffing());
        passiveChecks.add(new PassiveChecks.ClickjackingProtection());
        passiveChecks.add(new PassiveChecks.CorsPolicy());

        // Active checks
        activeChecks.add(new ActiveChecks.ReflectedXss());
        activeChecks.add(new ActiveChecks.SqlInjection());
        activeChecks.add(new ActiveChecks.CommandInjection());
        activeChecks.add(new ActiveChecks.PathTraversal());
        activeChecks.add(new ActiveChecks.OpenRedirect());
        activeChecks.add(new ActiveChecks.ServerSideRequestForgery());
        activeChecks.add(new ActiveChecks.XxeInjection());
        activeChecks.add(new ActiveChecks.SstiDetection());
        if (collaborator != null) {
            activeChecks.add(new ActiveChecks.BlindXss(collaborator));
            activeChecks.add(new ActiveChecks.BlindSsrf(collaborator));
        }
    }

    /** Run passive checks on a completed exchange. */
    public List<ScanIssue> passiveScan(HttpRequest req, HttpResponse resp, String url) {
        List<ScanIssue> found = new ArrayList<>();
        for (PassiveCheck check : passiveChecks) {
            try {
                found.addAll(check.check(req, resp, url));
            } catch (Exception ignored) { }
        }
        issues.addAll(found);
        return found;
    }

    /** Run active checks against a target using insertion points (parallelized via pool). */
    public List<ScanIssue> activeScan(HttpRequest baseReq, HttpResponse baseResp, String url,
                                       RequestSender sender) {
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(baseReq);
        List<Future<List<ScanIssue>>> futures = new ArrayList<>();
        for (ActiveCheck check : activeChecks) {
            for (RequestInsertionPoint point : points) {
                futures.add(pool.submit(() -> {
                    try {
                        return check.check(baseReq, baseResp, url, point, sender);
                    } catch (Exception e) {
                        return List.of();
                    }
                }));
            }
        }
        List<ScanIssue> found = new ArrayList<>();
        for (Future<List<ScanIssue>> f : futures) {
            try {
                found.addAll(f.get());
            } catch (Exception ignored) { }
        }
        issues.addAll(found);
        return found;
    }

    public List<ScanIssue> issues() { return List.copyOf(issues); }

    public void addPassiveCheck(PassiveCheck check) { passiveChecks.add(check); }
    public void addActiveCheck(ActiveCheck check) { activeChecks.add(check); }

    public void shutdown() { pool.shutdownNow(); }

    @FunctionalInterface
    public interface RequestSender {
        HttpResponse send(HttpRequest request);
    }
}
