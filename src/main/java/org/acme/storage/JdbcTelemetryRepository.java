package org.acme.storage;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.acme.analysis.*;
import org.acme.model.*;

public final class JdbcTelemetryRepository {

    private static final Logger LOGGER = System.getLogger(JdbcTelemetryRepository.class.getName());

    private final String jdbcUrl;

    public JdbcTelemetryRepository(String jdbcUrl) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl cannot be null");
        initSchema();
    }

    private void initSchema() {
        var ddlHazardState =
                """
                CREATE TABLE IF NOT EXISTS hazard_state (
                    hazard_type VARCHAR(64) PRIMARY KEY,
                    last_emitted VARCHAR(64) NOT NULL
                );
                """;
        var ddlSensorReadings =
                """
                CREATE TABLE IF NOT EXISTS sensor_readings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sensor_id VARCHAR(64) NOT NULL,
                    sensor_type VARCHAR(32) NOT NULL,
                    reading_value DOUBLE NOT NULL,
                    recorded_timestamp VARCHAR(64) NOT NULL
                );
                """;
        var ddlAlertHistory =
                """
                CREATE TABLE IF NOT EXISTS alert_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sensor_id VARCHAR(64) NOT NULL,
                    sensor_type VARCHAR(32) NOT NULL,
                    message TEXT NOT NULL,
                    recorded_timestamp VARCHAR(64) NOT NULL
                );
                """;

        var idxReadingsSensorTime =
                "CREATE INDEX IF NOT EXISTS idx_readings_sensor_time ON sensor_readings(sensor_id, recorded_timestamp);";
        var idxReadingsTime =
                "CREATE INDEX IF NOT EXISTS idx_readings_time ON sensor_readings(recorded_timestamp);";
        var idxAlertsTime =
                "CREATE INDEX IF NOT EXISTS idx_alerts_time ON alert_history(recorded_timestamp);";

        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.createStatement()) {
            // Apply SQLite performance pragmas for concurrent Virtual Thread writes
            if (jdbcUrl.startsWith("jdbc:sqlite:")) {
                stmt.execute("PRAGMA journal_mode = WAL;");
                stmt.execute("PRAGMA synchronous = NORMAL;");
                stmt.execute("PRAGMA busy_timeout = 5000;");
                stmt.execute("PRAGMA cache_size = -2000;");
            }

            stmt.executeUpdate(ddlHazardState);
            stmt.executeUpdate(ddlSensorReadings);
            stmt.executeUpdate(ddlAlertHistory);

            stmt.executeUpdate(idxReadingsSensorTime);
            stmt.executeUpdate(idxReadingsTime);
            stmt.executeUpdate(idxAlertsTime);

            LOGGER.log(Level.INFO, "Initialized optimized JDBC telemetry schema at {0}", jdbcUrl);
        } catch (SQLException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Failed to initialize JDBC schema at {0}: {1}",
                    jdbcUrl,
                    e.getMessage());
        }
    }

    public Optional<Instant> getLastEmitted(HazardType type) {
        if (type == null) {
            return Optional.empty();
        }
        var query = "SELECT last_emitted FROM hazard_state WHERE hazard_type = ?";
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(query)) {
            stmt.setString(1, type.name());
            try (var rs = stmt.executeQuery()) {
                if (rs.next()) {
                    var timestampStr = rs.getString(1);
                    return Optional.of(Instant.parse(timestampStr));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Error querying last emitted hazard for {0}: {1}",
                    type,
                    e.getMessage());
        }
        return Optional.empty();
    }

    public void recordEmitted(HazardType type, Instant timestamp) {
        if (type == null || timestamp == null) {
            return;
        }
        var upsert =
                """
                INSERT INTO hazard_state (hazard_type, last_emitted)
                VALUES (?, ?)
                ON CONFLICT(hazard_type) DO UPDATE SET last_emitted = excluded.last_emitted
                """;
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(upsert)) {
            stmt.setString(1, type.name());
            stmt.setString(2, timestamp.toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Error recording hazard emission for {0}: {1}",
                    type,
                    e.getMessage());
        }
    }

    public void saveReading(SensorReading reading) {
        if (reading == null) {
            return;
        }
        var insert =
                """
                INSERT INTO sensor_readings (sensor_id, sensor_type, reading_value, recorded_timestamp)
                VALUES (?, ?, ?, ?)
                """;
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(insert)) {
            stmt.setString(1, reading.sensorId());
            stmt.setString(2, reading.type().name());
            stmt.setDouble(3, reading.value());
            stmt.setString(4, reading.timestamp().toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(
                    Level.WARNING, "Error saving sensor reading {0}: {1}", reading, e.getMessage());
        }
    }

    public void saveAlert(Alert alert) {
        if (alert == null) {
            return;
        }
        var insert =
                """
                INSERT INTO alert_history (sensor_id, sensor_type, message, recorded_timestamp)
                VALUES (?, ?, ?, ?)
                """;
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(insert)) {
            stmt.setString(1, alert.sensorId());
            stmt.setString(2, alert.type().name());
            stmt.setString(3, alert.message());
            stmt.setString(4, alert.timestamp().toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.WARNING, "Error saving alert {0}: {1}", alert, e.getMessage());
        }
    }

    public List<SensorReading> getRecentReadingsFromDb(int limit) {
        var list = new ArrayList<SensorReading>();
        var query =
                """
                SELECT sensor_id, sensor_type, reading_value, recorded_timestamp
                FROM sensor_readings ORDER BY id DESC LIMIT ?
                """;
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, limit);
            try (var rs = stmt.executeQuery()) {
                while (rs.next()) {
                    var sensorId = rs.getString(1);
                    var typeStr = rs.getString(2);
                    var val = rs.getDouble(3);
                    var timestampStr = rs.getString(4);
                    list.add(
                            new SensorReading(
                                    sensorId,
                                    SensorType.valueOf(typeStr),
                                    val,
                                    Instant.parse(timestampStr)));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Error querying recent sensor readings from DB: {0}",
                    e.getMessage());
        }
        return list;
    }

    public List<SensorReading> getRecentReadingsForSensorFromDb(String sensorId, int limit) {
        if (sensorId == null || sensorId.isBlank()) {
            return List.of();
        }
        var list = new ArrayList<SensorReading>();
        var query =
                """
                SELECT sensor_id, sensor_type, reading_value, recorded_timestamp
                FROM sensor_readings WHERE sensor_id = ? ORDER BY id DESC LIMIT ?
                """;
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(query)) {
            stmt.setString(1, sensorId);
            stmt.setInt(2, limit);
            try (var rs = stmt.executeQuery()) {
                while (rs.next()) {
                    var sId = rs.getString(1);
                    var typeStr = rs.getString(2);
                    var val = rs.getDouble(3);
                    var timestampStr = rs.getString(4);
                    list.add(
                            new SensorReading(
                                    sId,
                                    SensorType.valueOf(typeStr),
                                    val,
                                    Instant.parse(timestampStr)));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Error querying recent sensor readings for {0}: {1}",
                    sensorId,
                    e.getMessage());
        }
        return list.reversed();
    }

    public List<Alert> getRecentAlertsFromDb(int limit) {
        var list = new ArrayList<Alert>();
        var query =
                """
                SELECT sensor_id, sensor_type, message, recorded_timestamp
                FROM alert_history ORDER BY id DESC LIMIT ?
                """;
        try (var conn = DriverManager.getConnection(jdbcUrl);
                var stmt = conn.prepareStatement(query)) {
            stmt.setInt(1, limit);
            try (var rs = stmt.executeQuery()) {
                while (rs.next()) {
                    var sensorId = rs.getString(1);
                    var typeStr = rs.getString(2);
                    var msg = rs.getString(3);
                    var timestampStr = rs.getString(4);
                    list.add(
                            new Alert(
                                    sensorId,
                                    SensorType.valueOf(typeStr),
                                    msg,
                                    Instant.parse(timestampStr)));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.WARNING, "Error querying recent alerts: {0}", e.getMessage());
        }
        return list;
    }

    public static TelemetryAnalyzer createAnalyzer(String jdbcUrl) {
        if (jdbcUrl == null
                || jdbcUrl.isBlank()
                || "memory".equalsIgnoreCase(jdbcUrl)
                || "none".equalsIgnoreCase(jdbcUrl)) {
            LOGGER.log(
                    Level.INFO,
                    "STORAGE ENGINE: In-Memory ConcurrentHashMap (no external JDBC URL provided)");
            return new TelemetryAnalyzer();
        }
        try {
            var repository = new JdbcTelemetryRepository(jdbcUrl);
            LOGGER.log(Level.INFO, "STORAGE ENGINE: SQLite JDBC Persistence ({0})", jdbcUrl);
            return new TelemetryAnalyzer(
                    AnomalyDetector::detect,
                    VectorPredictor::predictNextValue,
                    repository::getLastEmitted,
                    repository::recordEmitted,
                    repository::saveReading,
                    repository::saveAlert);
        } catch (Exception e) {
            LOGGER.log(
                    Level.WARNING,
                    "STORAGE ENGINE FALLBACK: Failed to initialize JDBC repository at ''{0}'': {1}. Falling back to In-Memory ConcurrentHashMap",
                    jdbcUrl,
                    e.getMessage());
            return new TelemetryAnalyzer();
        }
    }
}
