package dev.sluice.app.collab;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Self-hosted Collaborator: an HTTP and DNS listener that records out-of-band interactions.
 * Used to detect blind SSRF, blind XSS, blind XXE, etc.
 */
public final class CollaboratorServer implements AutoCloseable {
    public record Interaction(String id, Type type, String clientIp, String detail, Instant timestamp) { }
    public enum Type { HTTP, DNS, SMTP }

    private final String domain;
    private final int httpPort;
    private final int dnsPort;
    private final List<Interaction> interactions = new CopyOnWriteArrayList<>();
    private HttpServer httpServer;
    private DatagramSocket dnsSocket;
    private ExecutorService executor;
    private volatile boolean running;

    public CollaboratorServer(String domain, int httpPort, int dnsPort) {
        this.domain = domain;
        this.httpPort = httpPort;
        this.dnsPort = dnsPort;
    }

    public String generatePayload() {
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return id + "." + domain;
    }

    public void start() throws IOException {
        executor = Executors.newFixedThreadPool(2);
        running = true;

        httpServer = HttpServer.create(new InetSocketAddress("0.0.0.0", httpPort), 0);
        httpServer.createContext("/", this::handleHttp);
        httpServer.setExecutor(executor);
        httpServer.start();

        dnsSocket = new DatagramSocket(dnsPort);
        executor.submit(this::dnsLoop);
    }

    private void handleHttp(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String host = ex.getRequestHeaders().getFirst("Host");
        String clientIp = ex.getRemoteAddress().getAddress().getHostAddress();

        String id = extractId(host != null ? host : path);
        interactions.add(new Interaction(id, Type.HTTP, clientIp,
                ex.getRequestMethod() + " " + path + " Host: " + host, Instant.now()));

        byte[] resp = ("<html><body>Collaborator interaction recorded: " + id + "</body></html>")
                .getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "text/html");
        ex.sendResponseHeaders(200, resp.length);
        ex.getResponseBody().write(resp);
        ex.close();
    }

    private void dnsLoop() {
        byte[] buf = new byte[512];
        while (running) {
            try {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                dnsSocket.receive(packet);
                String query = extractDnsQuery(packet.getData(), packet.getLength());
                String clientIp = packet.getAddress().getHostAddress();
                String id = extractId(query);
                interactions.add(new Interaction(id, Type.DNS, clientIp,
                        "DNS query: " + query, Instant.now()));

                // Send a minimal A record response pointing to 127.0.0.1
                byte[] response = buildDnsResponse(packet.getData(), packet.getLength());
                DatagramPacket reply = new DatagramPacket(response, response.length,
                        packet.getAddress(), packet.getPort());
                dnsSocket.send(reply);
            } catch (IOException e) {
                if (running) continue;
                break;
            }
        }
    }

    private String extractId(String host) {
        if (host == null) return "unknown";
        // The ID is the first subdomain label before the collaborator domain.
        int dot = host.indexOf('.');
        if (dot > 0) return host.substring(0, dot);
        return host;
    }

    public static String extractDnsQuery(byte[] data, int len) {
        // Skip 12-byte DNS header, then read the QNAME labels.
        if (len < 13) return "";
        StringBuilder sb = new StringBuilder();
        int pos = 12;
        while (pos < len) {
            int labelLen = data[pos] & 0xFF;
            if (labelLen == 0) break;
            if (sb.length() > 0) sb.append('.');
            pos++;
            for (int i = 0; i < labelLen && pos < len; i++, pos++) {
                sb.append((char) (data[pos] & 0xFF));
            }
        }
        return sb.toString();
    }

    public static byte[] buildDnsResponse(byte[] query, int queryLen) {
        byte[] resp = new byte[queryLen + 16];
        System.arraycopy(query, 0, resp, 0, queryLen);
        // Set QR bit (response), AA, recursion available.
        resp[2] = (byte) 0x84;
        resp[3] = (byte) 0x00;
        // ANCOUNT = 1
        resp[6] = 0;
        resp[7] = 1;
        // Answer: pointer to QNAME at offset 12, type A, class IN, TTL 60, rdlength 4, 127.0.0.1
        int pos = queryLen;
        resp[pos++] = (byte) 0xC0;
        resp[pos++] = 0x0C; // pointer to QNAME
        resp[pos++] = 0;
        resp[pos++] = 1;    // TYPE A
        resp[pos++] = 0;
        resp[pos++] = 1;    // CLASS IN
        resp[pos++] = 0;
        resp[pos++] = 0;
        resp[pos++] = 0;
        resp[pos++] = 60;   // TTL 60s
        resp[pos++] = 0;
        resp[pos++] = 4;    // RDLENGTH
        resp[pos++] = 127;
        resp[pos++] = 0;
        resp[pos++] = 0;
        resp[pos++] = 1;    // 127.0.0.1
        byte[] result = new byte[pos];
        System.arraycopy(resp, 0, result, 0, pos);
        return result;
    }

    public List<Interaction> pollInteractions(String idPrefix) {
        return interactions.stream()
                .filter(i -> i.id().startsWith(idPrefix))
                .toList();
    }

    public List<Interaction> allInteractions() { return List.copyOf(interactions); }

    @Override
    public void close() {
        running = false;
        if (httpServer != null) httpServer.stop(0);
        if (dnsSocket != null) dnsSocket.close();
        if (executor != null) executor.shutdownNow();
    }
}
