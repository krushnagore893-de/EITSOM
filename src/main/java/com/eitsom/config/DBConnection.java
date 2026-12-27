package com.eitsom.config;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Centralized JDBC connection provider for MySQL 8.0+.
 * Precedence:
 *   1. Environment variables (EITSOM_DB_URL, EITSOM_DB_USER, EITSOM_DB_PASSWORD)
 *   2. db.properties on the classpath (src/main/java/db.properties)
 *   3. Safe localhost defaults
 */
public final class DBConnection {

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/eitsom_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "root";

    private static final String DB_URL;
    private static final String DB_USER;
    private static final String DB_PASSWORD;

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(
                    "MySQL JDBC Driver (com.mysql.cj.jdbc.Driver) not found in WEB-INF/lib.", e);
        }

        Properties props = new Properties();
        try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ignored) {
            // Fall back to env vars or defaults
        }

        String rawUrl = firstNonBlank(
                System.getenv("EITSOM_DB_URL"),
                props.getProperty("db.url"),
                DEFAULT_URL);
        if (!rawUrl.contains("connectTimeout=")) {
            rawUrl += (rawUrl.contains("?") ? "&" : "?") + "connectTimeout=3000&socketTimeout=15000";
        }
        DB_URL = rawUrl;
        DB_USER = firstNonBlank(
                System.getenv("EITSOM_DB_USER"),
                props.getProperty("db.user"),
                DEFAULT_USER);
        DB_PASSWORD = firstNonNull(
                System.getenv("EITSOM_DB_PASSWORD"),
                props.getProperty("db.password"),
                DEFAULT_PASSWORD);
    }

    private DBConnection() {
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    public static boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn.isValid(3);
        } catch (SQLException e) {
            return false;
        }
    }

    public static String getSafeUrlSummary() {
        int queryIdx = DB_URL.indexOf('?');
        return queryIdx >= 0 ? DB_URL.substring(0, queryIdx) : DB_URL;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }

    private static String firstNonNull(String... values) {
        for (String v : values) {
            if (v != null) {
                return v;
            }
        }
        return "";
    }
}
