package dev.sluice.core.store;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** Forward-only schema migrations keyed on PRAGMA user_version. */
final class Migrations {
    private Migrations() { }

    static final List<String[]> STEPS = List.of(
        new String[] {
            "CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL)",
            "CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, tool TEXT NOT NULL, ts_ms INTEGER NOT NULL,"
                + " remote TEXT NOT NULL, tls_json TEXT, protocol TEXT NOT NULL, request BLOB NOT NULL, response BLOB)",
            "CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)"
        },
        new String[] {
            "ALTER TABLE messages ADD COLUMN comment TEXT",
            "CREATE INDEX messages_tool_ts ON messages(tool, ts_ms)"
        },
        new String[] {
            "CREATE TABLE IF NOT EXISTS scan_issues ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "url TEXT NOT NULL, "
                + "name TEXT NOT NULL, "
                + "severity TEXT NOT NULL, "
                + "confidence TEXT NOT NULL, "
                + "detail TEXT, "
                + "remediation TEXT, "
                + "issue_type TEXT, "
                + "found_at TEXT DEFAULT CURRENT_TIMESTAMP)"
        });

    static final int LATEST = STEPS.size();

    static int current(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); var rs = s.executeQuery("PRAGMA user_version")) { return rs.getInt(1); }
    }

    /** Migrates up to {@code target}; refuses a database newer than this build understands. */
    static void migrate(Connection c, int target) throws SQLException {
        int v = current(c);
        if (v > LATEST) throw new SQLException("Project was written by a newer version (schema " + v + ", supported " + LATEST + ")");
        boolean auto = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            for (int next = v + 1; next <= target; next++) {
                try (Statement s = c.createStatement()) {
                    for (String sql : STEPS.get(next - 1)) s.execute(sql);
                    s.execute("PRAGMA user_version = " + next);
                }
                c.commit();
            }
        } catch (SQLException e) { c.rollback(); throw e; }
        finally { c.setAutoCommit(auto); }
    }
}
