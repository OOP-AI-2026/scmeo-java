package com.scmeo.repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public final class DatabaseInitializer {
    private final String jdbcUrl;

    public DatabaseInitializer(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
    }

    public Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
        }
        return conn;
    }

    public void initializeSchema() {
        String sqlTickets = """
            CREATE TABLE IF NOT EXISTS tickets (
                id TEXT PRIMARY KEY,
                created_at TEXT NOT NULL,
                equipment_id TEXT NOT NULL,
                equipment_code TEXT NOT NULL,
                equipment_critical INTEGER NOT NULL,
                equipment_age_months INTEGER NOT NULL,
                equipment_power_kw REAL NOT NULL,
                title TEXT NOT NULL,
                priority TEXT NOT NULL,
                status TEXT NOT NULL,
                assigned_tech_id TEXT,
                assigned_tech_name TEXT,
                assigned_tech_max INTEGER,
                diagnostic_notes TEXT
            )
            """;

        String sqlAudit = """
            CREATE TABLE IF NOT EXISTS ticket_audit (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ticket_id TEXT NOT NULL,
                timestamp TEXT NOT NULL,
                actor TEXT NOT NULL,
                from_status TEXT,
                to_status TEXT NOT NULL,
                reason TEXT NOT NULL,
                FOREIGN KEY (ticket_id) REFERENCES tickets(id) ON DELETE CASCADE
            )
            """;

        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.execute(sqlTickets);
            st.execute(sqlAudit);
        } catch (SQLException e) {
            throw new PersistenceException("Failed to initialize SQLite schema", e);
        }
    }
}
