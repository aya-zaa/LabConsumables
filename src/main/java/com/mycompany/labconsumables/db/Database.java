package com.mycompany.labconsumables.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Connection settings for the local MySQL server provided by XAMPP.
 *
 * <p>Defaults match a fresh XAMPP installation (localhost, root, no
 * password). They can be overridden with the environment variables
 * LAB_DB_HOST, LAB_DB_PORT, LAB_DB_USER and LAB_DB_PASSWORD when the
 * database lives on another machine.</p>
 */
public final class Database {

    public static final String DB_NAME = "lab_consumables";

    private static final String HOST = env("LAB_DB_HOST", "localhost");
    private static final String PORT = env("LAB_DB_PORT", "3306");
    private static final String USER = env("LAB_DB_USER", "root");
    private static final String PASSWORD = env("LAB_DB_PASSWORD", "");

    private Database() {
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /** Connects to the MySQL server itself, without selecting a database. */
    public static Connection connectToServer() throws SQLException {
        return DriverManager.getConnection(
                "jdbc:mysql://" + HOST + ":" + PORT
                        + "/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Africa/Algiers",
                USER, PASSWORD);
    }

    /** Connects to the application database. */
    public static Connection connect() throws SQLException {
        return DriverManager.getConnection(
                "jdbc:mysql://" + HOST + ":" + PORT + "/" + DB_NAME
                        + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Africa/Algiers"
                        + "&useUnicode=true&characterEncoding=UTF-8",
                USER, PASSWORD);
    }
}
