package dev.sluice.proxy;

import dev.sluice.core.proxy.InterceptGate;
import dev.sluice.core.proxy.Rewriter;
import java.nio.file.Files;
import java.nio.file.Path;

/** Headless entry point: loads or creates the CA in the given directory and logs each exchange to stdout. */
public final class ProxyMain {
    private ProxyMain() { }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        Path dir = Path.of(args.length > 1 ? args[1] : System.getProperty("user.home") + "/.local/share/sluice");
        Files.createDirectories(dir);
        Path p12 = dir.resolve("ca.p12");
        CertificateAuthority ca = Files.exists(p12) ? CertificateAuthority.load(p12) : CertificateAuthority.generate("Sluice CA");
        if (!Files.exists(p12)) ca.save(p12);
        Files.writeString(dir.resolve("ca.pem"), ca.rootPem());
        ProxyServer s = new ProxyServer(new ProxyServer.Config("127.0.0.1", port, true, true), ca,
            (q, r, m) -> System.out.println(q.method() + " " + q.target() + " -> "
                + r.map(x -> String.valueOf(x.status())).orElse("no response") + (m.tls().isPresent() ? " [tls]" : "")),
            InterceptGate.PASS_THROUGH, Rewriter.IDENTITY, (sc, h, po, pa) -> true).start();
        System.out.println("listening on 127.0.0.1:" + s.port() + ", CA at " + dir.resolve("ca.pem"));
        Thread.currentThread().join();
    }
}
