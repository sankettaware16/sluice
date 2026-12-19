package dev.sluice.api;

import dev.sluice.api.http.HttpHandler;
import dev.sluice.api.proxy.ProxyListener;
import dev.sluice.api.scanner.ScanCheck;
import dev.sluice.api.scanner.ScanIssue;
import java.util.List;

/** Root API object provided to extensions. */
public interface SluiceApi {
    /** Register a handler that sees every HTTP exchange through the proxy. */
    void registerHttpHandler(HttpHandler handler);

    /** Register a listener for proxy events (new connection, intercept, etc.). */
    void registerProxyListener(ProxyListener listener);

    /** Register a custom scan check. */
    void registerScanCheck(ScanCheck check);

    /** Report a custom issue to the scanner results. */
    void reportIssue(ScanIssue issue);

    /** Get the tool name for logging. */
    String toolName();

    /** Send an HTTP request and get the response. */
    dev.sluice.api.http.HttpRequestResponse sendRequest(dev.sluice.api.http.HttpService service,
                                                          byte[] request);

    /** Get the current site map entries. */
    List<dev.sluice.api.http.HttpRequestResponse> siteMap(String urlPrefix);

    /** Log a message to the extension output. */
    void log(String message);

    /** Log an error to the extension output. */
    void logError(String message);

    /** Set the extension's custom tab in the UI. */
    void setExtensionTab(String title, javax.swing.JComponent component);
}
