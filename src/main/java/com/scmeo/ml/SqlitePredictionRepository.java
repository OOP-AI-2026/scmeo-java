package com.scmeo.ml;

import com.scmeo.repository.DatabaseInitializer;
import com.scmeo.repository.PersistenceException;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public class SqlitePredictionRepository implements PredictionRepository {
    private final DatabaseInitializer db;

    public SqlitePredictionRepository(DatabaseInitializer db) {
        this.db = Objects.requireNonNull(db);
        initTable();
    }

    private void initTable() {
        String sql = """
            CREATE TABLE IF NOT EXISTS predictions (
                id TEXT PRIMARY KEY,
                predicted_at TEXT NOT NULL,
                equipment_code TEXT NOT NULL,
                model_version TEXT NOT NULL,
                predicted_risk TEXT NOT NULL,
                confidence REAL NOT NULL,
                age_months REAL NOT NULL,
                prev_failures REAL NOT NULL,
                avg_power_kw REAL NOT NULL,
                temp_delta REAL NOT NULL,
                zone_criticality REAL NOT NULL
            )
            """;
        try (Connection conn = db.getConnection(); Statement st = conn.createStatement()) {
            st.execute(sql);
        } catch (SQLException e) {
            throw new PersistenceException("Failed to init predictions table", e);
        }
    }

    @Override
    public PredictionRecord save(PredictionRecord r) {
        String sql = """
            INSERT INTO predictions (
                id, predicted_at, equipment_code, model_version, predicted_risk, confidence,
                age_months, prev_failures, avg_power_kw, temp_delta, zone_criticality
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, r.id());
            ps.setString(2, r.predictedAt().toString());
            ps.setString(3, r.equipmentCode());
            ps.setString(4, r.modelVersion());
            ps.setString(5, r.predictedRisk());
            ps.setDouble(6, r.confidence());
            ps.setDouble(7, r.features().ageMonths());
            ps.setDouble(8, r.features().prevFailures());
            ps.setDouble(9, r.features().avgPowerKw());
            ps.setDouble(10, r.features().tempDelta());
            ps.setDouble(11, r.features().zoneCriticality());
            ps.executeUpdate();
            return r;
        } catch (SQLException e) {
            throw new PersistenceException("Failed to save prediction " + r.id(), e);
        }
    }

    @Override
    public List<PredictionRecord> findAll() {
        String sql = "SELECT * FROM predictions ORDER BY predicted_at DESC";
        List<PredictionRecord> out = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new PredictionRecord(
                    rs.getString("id"),
                    Instant.parse(rs.getString("predicted_at")),
                    rs.getString("equipment_code"),
                    rs.getString("model_version"),
                    rs.getString("predicted_risk"),
                    rs.getDouble("confidence"),
                    new EquipmentFeatures(
                        rs.getDouble("age_months"),
                        rs.getDouble("prev_failures"),
                        rs.getDouble("avg_power_kw"),
                        rs.getDouble("temp_delta"),
                        rs.getDouble("zone_criticality")
                    )
                ));
            }
            return out;
        } catch (SQLException e) {
            throw new PersistenceException("Failed to list predictions", e);
        }
    }
}
