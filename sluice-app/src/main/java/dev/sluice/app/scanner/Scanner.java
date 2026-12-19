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
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Orchestrates passive and active scanning against traffic or targets. */
public final class Scanner {
    private final List<PassiveCheck> passiveChecks = new CopyOnWriteArrayList<>();
    private final List<ActiveCheck> activeChecks = new CopyOnWriteArrayList<>();
    private final List<ScanIssue> issues = new CopyOnWriteArrayList<>();
    private volatile ExecutorService pool;
    private volatile int threadCount;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private volatile int requestDelayMs = 0;
    private volatile int maxConcurrentRequests = 10;
    private final Semaphore requestSemaphore;
    private dev.sluice.app.collab.CollaboratorServer collaborator;

    public Scanner() {
        this(8, null);
    }

    public Scanner(dev.sluice.app.collab.CollaboratorServer collaborator) {
        this(8, collaborator);
    }

    public Scanner(int threads, dev.sluice.app.collab.CollaboratorServer collaborator) {
        this.threadCount = threads;
        this.collaborator = collaborator;
        this.pool = Executors.newFixedThreadPool(threads);
        this.requestSemaphore = new Semaphore(maxConcurrentRequests);
        registerBuiltinChecks();
    }

    public void setCollaborator(dev.sluice.app.collab.CollaboratorServer collaborator) {
        this.collaborator = collaborator;
        activeChecks.add(new ActiveChecks.BlindXss(collaborator));
        activeChecks.add(new ActiveChecks.BlindSsrf(collaborator));
    }

    public void setThreadCount(int threads) {
        if (threads < 1 || threads > 64) return;
        this.threadCount = threads;
        ExecutorService old = this.pool;
        this.pool = Executors.newFixedThreadPool(threads);
        old.shutdown();
    }

    public int threadCount() { return threadCount; }

    public void setRequestDelayMs(int ms) { this.requestDelayMs = Math.max(0, ms); }
    public int requestDelayMs() { return requestDelayMs; }

    public void setMaxConcurrentRequests(int max) {
        this.maxConcurrentRequests = Math.max(1, max);
    }

    public void cancel() { cancelled.set(true); }
    public void resetCancel() { cancelled.set(false); }
    public boolean isCancelled() { return cancelled.get(); }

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
        passiveChecks.add(new PassiveChecks.CspQuality());
        passiveChecks.add(new PassiveChecks.ReferrerPolicy());
        passiveChecks.add(new PassiveChecks.CacheableSensitiveResponse());
        passiveChecks.add(new PassiveChecks.SubresourceIntegrity());
        passiveChecks.add(new PassiveChecks.JwtInResponse());
        passiveChecks.add(new PassiveChecks.VulnerableJsLibraries());

        // Active checks
        activeChecks.add(new ActiveChecks.ReflectedXss());
        activeChecks.add(new ActiveChecks.SqlInjection());
        activeChecks.add(new ActiveChecks.CommandInjection());
        activeChecks.add(new ActiveChecks.PathTraversal());
        activeChecks.add(new ActiveChecks.OpenRedirect());
        activeChecks.add(new ActiveChecks.ServerSideRequestForgery());
        activeChecks.add(new ActiveChecks.XxeInjection());
        activeChecks.add(new ActiveChecks.SstiDetection());
        activeChecks.add(new ActiveChecks.CrlfInjection());
        activeChecks.add(new ActiveChecks.NoSqlInjection());
        activeChecks.add(new ActiveChecks.LdapInjection());
        activeChecks.add(new ActiveChecks.InsecureDeserialization());
        activeChecks.add(new ActiveChecks.HeaderInjection());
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
        cancelled.set(false);
        List<RequestInsertionPoint> points = RequestInsertionPoint.extract(baseReq);
        RequestSender throttledSender = req -> {
            if (cancelled.get()) return null;
            if (requestDelayMs > 0) {
                try { Thread.sleep(requestDelayMs); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            return sender.send(req);
        };

        List<Future<List<ScanIssue>>> futures = new ArrayList<>();
        for (ActiveCheck check : activeChecks) {
            for (RequestInsertionPoint point : points) {
                if (cancelled.get()) break;
                futures.add(pool.submit(() -> {
                    if (cancelled.get()) return List.<ScanIssue>of();
                    try {
                        return check.check(baseReq, baseResp, url, point, throttledSender);
                    } catch (Exception e) {
                        return List.of();
                    }
                }));
            }
        }
        List<ScanIssue> found = new ArrayList<>();
        for (Future<List<ScanIssue>> f : futures) {
            if (cancelled.get()) break;
            try {
                var result = f.get(60, TimeUnit.SECONDS);
                found.addAll(result);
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
