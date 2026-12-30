package com.scmeo.repository;

import com.scmeo.domain.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public class SqliteTicketRepository implements TicketRepository {
    private final DatabaseInitializer db;

    public SqliteTicketRepository(DatabaseInitializer db) {
        this.db = Objects.requireNonNull(db, "db must not be null");
        this.db.initializeSchema();
    }

    @Override
    public MaintenanceTicket save(MaintenanceTicket ticket) {
        Objects.requireNonNull(ticket, "ticket must not be null");
        String upsertTicket = """
            INSERT INTO tickets (
                id, created_at, equipment_id, equipment_code, equipment_critical,
                equipment_age_months, equipment_power_kw, title, priority, status,
                assigned_tech_id, assigned_tech_name, assigned_tech_max, diagnostic_notes
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                title = excluded.title,
                priority = excluded.priority,
                status = excluded.status,
                assigned_tech_id = excluded.assigned_tech_id,
                assigned_tech_name = excluded.assigned_tech_name,
                assigned_tech_max = excluded.assigned_tech_max,
                diagnostic_notes = excluded.diagnostic_notes
            """;

        String deleteAudit = "DELETE FROM ticket_audit WHERE ticket_id = ?";
        String insertAudit = """
            INSERT INTO ticket_audit (ticket_id, timestamp, actor, from_status, to_status, reason)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(upsertTicket)) {
                Equipment eq = ticket.getEquipment();
                Technician tech = ticket.getAssignedTechnician();

                ps.setString(1, ticket.getId());
                ps.setString(2, ticket.getCreatedAt().toString());
                ps.setString(3, eq.getId());
                ps.setString(4, eq.getCode());
                ps.setInt(5, eq.isCritical() ? 1 : 0);
                ps.setInt(6, eq.getAgeMonths());
                ps.setDouble(7, eq instanceof ServerRack rack ? rack.getAvgPowerKw() : 0.0);
                ps.setString(8, ticket.getTitle());
                ps.setString(9, ticket.getPriority().name());
                ps.setString(10, ticket.getStatus().name());
                ps.setString(11, tech != null ? tech.getId() : null);
                ps.setString(12, tech != null ? tech.getName() : null);
                ps.setObject(13, tech != null ? 5 : null);
                ps.setString(14, ticket.getDiagnosticNotes());
                ps.executeUpdate();
            }

            try (PreparedStatement del = conn.prepareStatement(deleteAudit)) {
                del.setString(1, ticket.getId());
                del.executeUpdate();
            }

            try (PreparedStatement ins = conn.prepareStatement(insertAudit)) {
                for (AuditEntry entry : ticket.getAuditHistory()) {
                    ins.setString(1, ticket.getId());
                    ins.setString(2, entry.timestamp().toString());
                    ins.setString(3, entry.actor());
                    ins.setString(4, entry.fromStatus() != null ? entry.fromStatus().name() : null);
                    ins.setString(5, entry.toStatus().name());
                    ins.setString(6, entry.reason());
                    ins.addBatch();
                }
                ins.executeBatch();
            }

            conn.commit();
            return ticket;
        } catch (SQLException e) {
            throw new PersistenceException("Failed to save ticket " + ticket.getId(), e);
        }
    }

    @Override
    public Optional<MaintenanceTicket> findById(String id) {
        String sql = "SELECT * FROM tickets WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapRow(conn, rs));
            }
        } catch (SQLException e) {
            throw new PersistenceException("Failed to fetch ticket " + id, e);
        }
    }

    @Override
    public List<MaintenanceTicket> findAll() {
        String sql = "SELECT * FROM tickets ORDER BY created_at DESC";
        List<MaintenanceTicket> result = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(conn, rs));
            }
            return result;
        } catch (SQLException e) {
            throw new PersistenceException("Failed to list tickets", e);
        }
    }

    @Override
    public boolean deleteById(String id) {
        String sql = "DELETE FROM tickets WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new PersistenceException("Failed to delete ticket " + id, e);
        }
    }

    @Override
    public List<MaintenanceTicket> findByFilter(TicketStatus status) {
        return findAll().stream()
            .filter(t -> status == null || t.getStatus() == status)
            .toList();
    }

    @Override
    public List<MaintenanceTicket> findByFilter(TicketStatus status, Priority minPriority) {
        return findAll().stream()
            .filter(t -> status == null || t.getStatus() == status)
            .filter(t -> minPriority == null || t.getPriority().ordinal() >= minPriority.ordinal())
            .toList();
    }

    @Override
    public List<MaintenanceTicket> searchByKeyword(String keyword) {
        String needle = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        return findAll().stream()
            .filter(t -> t.getId().toLowerCase(Locale.ROOT).contains(needle)
                || t.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                || t.getEquipment().getCode().toLowerCase(Locale.ROOT).contains(needle))
            .toList();
    }

    private MaintenanceTicket mapRow(Connection conn, ResultSet rs) throws SQLException {
        String id = rs.getString("id");
        Instant createdAt = Instant.parse(rs.getString("created_at"));
        Equipment eq = new ServerRack(
            rs.getString("equipment_id"),
            createdAt,
            rs.getString("equipment_code"),
            rs.getInt("equipment_critical") == 1,
            rs.getInt("equipment_age_months"),
            rs.getDouble("equipment_power_kw")
        );
        Priority priority = Priority.valueOf(rs.getString("priority"));
        MaintenanceTicket ticket = new MaintenanceTicket(id, createdAt, eq, rs.getString("title"), priority);

        String techId = rs.getString("assigned_tech_id");
        if (techId != null) {
            int maxActive = Math.max(1, rs.getInt("assigned_tech_max"));
            ticket.assignTechnician(new Technician(techId, rs.getString("assigned_tech_name"), maxActive));
        }
        ticket.setDiagnosticNotes(rs.getString("diagnostic_notes"));

        // Reconstruit l'historique d'audit complet sans dupliquer l'entrée initiale
        List<AuditEntry> audits = loadAudit(conn, id);
        if (!audits.isEmpty()) {
            // Utilise réflexion légère ou champ dédié si besoin ; ici on garde un accès propre via package
            TicketStatus targetStatus = TicketStatus.valueOf(rs.getString("status"));
            ticket.restoreStateAndAudit(targetStatus, audits);
        }
        return ticket;
    }

    private List<AuditEntry> loadAudit(Connection conn, String ticketId) throws SQLException {
        String sql = "SELECT * FROM ticket_audit WHERE ticket_id = ? ORDER BY id ASC";
        List<AuditEntry> entries = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ticketId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String fromRaw = rs.getString("from_status");
                    entries.add(new AuditEntry(
                        Instant.parse(rs.getString("timestamp")),
                        rs.getString("actor"),
                        fromRaw != null ? TicketStatus.valueOf(fromRaw) : null,
                        TicketStatus.valueOf(rs.getString("to_status")),
                        rs.getString("reason")
                    ));
                }
            }
        }
        return entries;
    }
}
