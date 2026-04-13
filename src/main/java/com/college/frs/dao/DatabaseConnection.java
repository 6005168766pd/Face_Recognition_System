package com.college.frs.dao;

import com.college.frs.utils.Config;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Provides JDBC connections to MySQL.
 *
 * Opens a new connection per call — sufficient for a single-user desktop app.
 * Credentials come from {@link Config} (which reads config.properties if present).
 */
public final class DatabaseConnection {

    private static final Logger LOG = LoggerFactory.getLogger(DatabaseConnection.class);

    private DatabaseConnection() {}

    /**
     * Returns a live {@link Connection}.  The caller is responsible for closing it
     * (use try-with-resources).
     */
    public static Connection getConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC driver not found on classpath", e);
        }
        Connection con = DriverManager.getConnection(
                Config.DB_URL, Config.DB_USER, Config.DB_PASSWORD);
        LOG.debug("DB connection opened");
        return con;
    }

    /** Quick reachability check — returns true if a connection can be opened. */
    public static boolean testConnection() {
        try (Connection c = getConnection()) {
            return c != null && !c.isClosed();
        } catch (SQLException e) {
            LOG.warn("DB connectivity test failed: {}", e.getMessage());
            return false;
        }
    }
}