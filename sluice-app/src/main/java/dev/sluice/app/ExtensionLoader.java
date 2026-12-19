package dev.sluice.app;

import dev.sluice.api.SluiceApi;
import dev.sluice.api.SluiceExtension;
import dev.sluice.api.http.HttpHandler;
import dev.sluice.api.http.HttpRequestResponse;
import dev.sluice.api.http.HttpService;
import dev.sluice.api.proxy.ProxyListener;
import dev.sluice.api.scanner.ScanCheck;
import dev.sluice.api.scanner.ScanIssue;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.jar.JarFile;

/** Loads extension jars via ServiceLoader or jar manifest. */
public final class ExtensionLoader {
    private final List<SluiceExtension> loaded = new CopyOnWriteArrayList<>();
    private final List<URLClassLoader> classLoaders = new CopyOnWriteArrayList<>();
    private final List<HttpHandler> httpHandlers = new CopyOnWriteArrayList<>();
    private final List<ProxyListener> proxyListeners = new CopyOnWriteArrayList<>();
    private final List<ScanCheck> scanChecks = new CopyOnWriteArrayList<>();
    private final List<ScanIssue> issues = new CopyOnWriteArrayList<>();
    private final MainWindow main;

    ExtensionLoader(MainWindow main) { this.main = main; }

    public boolean loadJar(Path jarPath) {
        try {
            URL url = jarPath.toUri().toURL();
            URLClassLoader cl = new URLClassLoader(new URL[]{url}, getClass().getClassLoader());
            classLoaders.add(cl);

            String mainClass = null;
            try (JarFile jf = new JarFile(jarPath.toFile())) {
                var manifest = jf.getManifest();
                if (manifest != null) {
                    mainClass = manifest.getMainAttributes().getValue("Extension-Class");
                }
            }

            if (mainClass != null) {
                Class<?> clz = cl.loadClass(mainClass);
                if (SluiceExtension.class.isAssignableFrom(clz)) {
                    SluiceExtension ext = (SluiceExtension) clz.getDeclaredConstructor().newInstance();
                    ext.initialize(createApi(ext.name()));
                    loaded.add(ext);
                    return true;
                }
            }

            ServiceLoader<SluiceExtension> sl = ServiceLoader.load(SluiceExtension.class, cl);
            for (SluiceExtension ext : sl) {
                ext.initialize(createApi(ext.name()));
                loaded.add(ext);
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private SluiceApi createApi(String extName) {
        return new SluiceApi() {
            @Override public void registerHttpHandler(HttpHandler h) { httpHandlers.add(h); }
            @Override public void registerProxyListener(ProxyListener l) { proxyListeners.add(l); }
            @Override public void registerScanCheck(ScanCheck c) { scanChecks.add(c); }
            @Override public void reportIssue(ScanIssue issue) { issues.add(issue); }
            @Override public String toolName() { return extName; }
            @Override public HttpRequestResponse sendRequest(HttpService svc, byte[] request) { return null; }
            @Override public List<HttpRequestResponse> siteMap(String prefix) { return List.of(); }
            @Override public void log(String msg) { System.out.println("[" + extName + "] " + msg); }
            @Override public void logError(String msg) { System.err.println("[" + extName + "] " + msg); }
            @Override public void setExtensionTab(String title, javax.swing.JComponent c) { }
        };
    }

    public List<SluiceExtension> loaded() { return List.copyOf(loaded); }
    public List<HttpHandler> httpHandlers() { return List.copyOf(httpHandlers); }
    public List<ScanCheck> scanChecks() { return List.copyOf(scanChecks); }

    public void unloadAll() {
        loaded.forEach(SluiceExtension::unload);
        loaded.clear();
        httpHandlers.clear();
        proxyListeners.clear();
        scanChecks.clear();
        for (URLClassLoader cl : classLoaders) {
            try { cl.close(); } catch (Exception ignored) {}
        }
        classLoaders.clear();
    }
}
