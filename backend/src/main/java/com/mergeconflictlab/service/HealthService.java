package com.mergeconflictlab.service;

import com.mergeconflictlab.dto.HealthResponse;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

/**
 * Checks application and MySQL database connectivity for the health endpoint.
 */
@Service
public class HealthService {

    private static final String APPLICATION_NAME = "MergeConflict Lab Backend";
    private final DataSource dataSource;

    public HealthService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Verifies that a MySQL connection can be opened and executes a lightweight query.
     *
     * @return HealthResponse describing backend and database status
     */
    public HealthResponse checkHealth() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT DATABASE()");
             ResultSet resultSet = statement.executeQuery()) {

            String currentDb = "unknown";
            if (resultSet.next() && resultSet.getString(1) != null) {
                currentDb = resultSet.getString(1);
            }

            return new HealthResponse(
                    "UP",
                    APPLICATION_NAME,
                    "UP",
                    currentDb,
                    "Backend and MySQL database connection are healthy.",
                    Instant.now()
            );
        } catch (SQLException ex) {
            return new HealthResponse(
                    "DEGRADED",
                    APPLICATION_NAME,
                    "DOWN",
                    "unavailable",
                    "Database connection failed: " + ex.getMessage(),
                    Instant.now()
            );
        }
    }
}
