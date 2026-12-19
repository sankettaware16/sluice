package dev.sluice.core.store;

import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** One project = one SQLite file. Thread-safe via a single guarded connection. */
public final class ProjectStore implements AutoCloseable {
    public record StoredMessage(long id, HttpRequest request, Optional<HttpResponse> response,
                                MessageMetadata metadata, String comment) { }

    public record ScanIssueRow(long id, String url, String name, String severity, String confidence,
                               String detail, String remediation, String issueType, String foundAt) { }

    private final Connection db;
    private final Path file;
    private final Object lock = new Object();

    private ProjectStore(Connection db, Path file) { this.db = db; this.file = file; }

    public static ProjectStore open(Path file) { return open(file, Migrations.LATEST); }

    /** Package-visible so tests can create an older-schema project. */
    static ProjectStore open(Path file, int migrateTo) {
        try {
            Connection c = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            try (Statement s = c.createStatement()) {
                s.execute("PRAGMA journal_mode=WAL");
                s.execute("PRAGMA synchronous=NORMAL");
            }
            Migrations.migrate(c, migrateTo);
            return new ProjectStore(c, file);
        } catch (SQLException e) { throw new StoreException(e); }
    }

    public int schemaVersion() {
        synchronized (lock) { try { return Migrations.current(db); } catch (SQLException e) { throw new StoreException(e); } }
    }

    public long saveMessage(HttpRequest req, Optional<HttpResponse> resp, MessageMetadata md) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement(
                "INSERT INTO messages(tool, ts_ms, remote, tls_json, protocol, request, response) VALUES(?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, md.source().name());
                ps.setLong(2, md.timestamp().toEpochMilli());
                ps.setString(3, md.remoteAddress());
                ps.setString(4, md.tls().map(t -> String.join("\u0001", t.protocol(), t.cipherSuite(), t.serverName())).orElse(null));
                ps.setString(5, req.protocol().name());
                ps.setBytes(6, MessageCodec.encode(req));
                if (resp.isPresent()) ps.setBytes(7, MessageCodec.encode(resp.get())); else ps.setNull(7, java.sql.Types.BLOB);
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) { k.next(); return k.getLong(1); }
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public Optional<StoredMessage> load(long id) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement("SELECT * FROM messages WHERE id=?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(row(rs)) : Optional.empty(); }
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public List<StoredMessage> listByTool(MessageMetadata.Tool tool) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement("SELECT * FROM messages WHERE tool=? ORDER BY ts_ms, id")) {
                ps.setString(1, tool.name());
                List<StoredMessage> out = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) { while (rs.next()) out.add(row(rs)); }
                return out;
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public void setComment(long id, String comment) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement("UPDATE messages SET comment=? WHERE id=?")) {
                ps.setString(1, comment); ps.setLong(2, id); ps.executeUpdate();
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    private static StoredMessage row(ResultSet rs) throws SQLException {
        byte[] resp = rs.getBytes("response");
        String tls = rs.getString("tls_json");
        Optional<MessageMetadata.TlsInfo> ti = Optional.empty();
        if (tls != null) { String[] p = tls.split("\u0001", -1); if (p.length >= 3) ti = Optional.of(new MessageMetadata.TlsInfo(p[0], p[1], p[2])); }
        MessageMetadata md = new MessageMetadata(MessageMetadata.Tool.valueOf(rs.getString("tool")),
            Instant.ofEpochMilli(rs.getLong("ts_ms")), rs.getString("remote"), ti);
        // comment column exists from schema v2; load() always runs on migrated projects
        String comment = rs.getString("comment");
        return new StoredMessage(rs.getLong("id"), MessageCodec.decodeRequest(rs.getBytes("request")),
            resp == null ? Optional.empty() : Optional.of(MessageCodec.decodeResponse(resp)), md, comment);
    }

    public void putSetting(String key, String value) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement("INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")) {
                ps.setString(1, key); ps.setString(2, value); ps.executeUpdate();
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public Optional<String> getSetting(String key) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement("SELECT value FROM settings WHERE key=?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty(); }
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public Map<String, String> allSettings() {
        synchronized (lock) {
            Map<String, String> m = new LinkedHashMap<>();
            try (Statement s = db.createStatement(); ResultSet rs = s.executeQuery("SELECT key,value FROM settings ORDER BY key")) {
                while (rs.next()) m.put(rs.getString(1), rs.getString(2));
            } catch (SQLException e) { throw new StoreException(e); }
            return m;
        }
    }

    /** Copies the live project to {@code target} (must not exist) without closing it. */
    public void snapshot(Path target) {
        if (Files.exists(target)) throw new StoreException(new SQLException("Snapshot target already exists: " + target));
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement("VACUUM INTO ?")) {
                ps.setString(1, target.toAbsolutePath().toString()); ps.execute();
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public String exportConfig() { return ConfigJson.write(allSettings()); }

    /** Applies all entries atomically; invalid input changes nothing. */
    public void importConfig(String json) {
        Map<String, String> parsed = ConfigJson.read(json);
        synchronized (lock) {
            try {
                db.setAutoCommit(false);
                try (PreparedStatement ps = db.prepareStatement("INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")) {
                    for (Map.Entry<String, String> e : parsed.entrySet()) { ps.setString(1, e.getKey()); ps.setString(2, e.getValue()); ps.executeUpdate(); }
                }
                db.commit();
            } catch (SQLException e) {
                try { db.rollback(); } catch (SQLException ignored) { }
                throw new StoreException(e);
            } finally { try { db.setAutoCommit(true); } catch (SQLException ignored) { } }
        }
    }

    public long insertScanIssue(ScanIssueRow row) {
        synchronized (lock) {
            try (PreparedStatement ps = db.prepareStatement(
                "INSERT INTO scan_issues(url, name, severity, confidence, detail, remediation, issue_type) VALUES(?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, row.url());
                ps.setString(2, row.name());
                ps.setString(3, row.severity());
                ps.setString(4, row.confidence());
                ps.setString(5, row.detail());
                ps.setString(6, row.remediation());
                ps.setString(7, row.issueType());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) { k.next(); return k.getLong(1); }
            } catch (SQLException e) { throw new StoreException(e); }
        }
    }

    public List<ScanIssueRow> listScanIssues() {
        synchronized (lock) {
            List<ScanIssueRow> out = new ArrayList<>();
            try (Statement s = db.createStatement();
                 ResultSet rs = s.executeQuery("SELECT id, url, name, severity, confidence, detail, remediation, issue_type, found_at FROM scan_issues ORDER BY found_at DESC")) {
                while (rs.next()) {
                    out.add(new ScanIssueRow(rs.getLong("id"), rs.getString("url"), rs.getString("name"),
                            rs.getString("severity"), rs.getString("confidence"), rs.getString("detail"),
                            rs.getString("remediation"), rs.getString("issue_type"), rs.getString("found_at")));
                }
            } catch (SQLException e) { throw new StoreException(e); }
            return out;
        }
    }

    public Path file() { return file; }

    @Override public void close() {
        synchronized (lock) { try { db.close(); } catch (SQLException e) { throw new StoreException(e); } }
    }
}
