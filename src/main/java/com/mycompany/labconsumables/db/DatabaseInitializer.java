package com.mycompany.labconsumables.db;

import com.mycompany.labconsumables.util.PasswordUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Prepares the database automatically at startup.
 *
 * <p>First run on a machine: creates the {@code lab_consumables} database,
 * every table, the default laboratory and the two starter accounts
 * (Aya the engineer / Israa the technician) and sample laboratory data.
 * Later runs find everything already present and
 * change nothing, so the data accumulated by the users is kept.</p>
 *
 * <p>Every statement uses IF NOT EXISTS / INSERT IGNORE, which makes this
 * initialization safe to run on every launch.</p>
 */
public final class DatabaseInitializer {

    private DatabaseInitializer() {
    }

    public static void initialize() throws SQLException {
        createDatabaseIfMissing();
        try (Connection connection = Database.connect()) {
            createTables(connection);
            seedDefaults(connection);
            fixLooseStockOnce(connection);
        }
    }

    private static void createDatabaseIfMissing() throws SQLException {
        try (Connection connection = Database.connectToServer();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE IF NOT EXISTS " + Database.DB_NAME
                    + " CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }
    }

    private static void createTables(Connection connection) throws SQLException {
        String[] tables = {
            """
            CREATE TABLE IF NOT EXISTS app_settings (
                setting_key VARCHAR(80) PRIMARY KEY,
                setting_value VARCHAR(255) NOT NULL
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS users (
                id INT AUTO_INCREMENT PRIMARY KEY,
                username VARCHAR(60) NOT NULL UNIQUE,
                password_hash VARCHAR(255) NOT NULL,
                password_salt VARCHAR(255) NOT NULL,
                full_name VARCHAR(120) NOT NULL,
                role ENUM('ENGINEER','TECHNICIAN') NOT NULL,
                active BOOLEAN NOT NULL DEFAULT TRUE,
                created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS laboratories (
                id INT AUTO_INCREMENT PRIMARY KEY,
                name VARCHAR(150) NOT NULL,
                faculty VARCHAR(150),
                department VARCHAR(150)
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS rooms (
                id INT AUTO_INCREMENT PRIMARY KEY,
                laboratory_id INT NOT NULL,
                name VARCHAR(150) NOT NULL,
                capacity INT NOT NULL DEFAULT 0,
                desks INT NOT NULL DEFAULT 0,
                equipment VARCHAR(255),
                archived BOOLEAN NOT NULL DEFAULT FALSE,
                CONSTRAINT fk_rooms_laboratory FOREIGN KEY (laboratory_id)
                    REFERENCES laboratories(id)
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS products (
                id INT AUTO_INCREMENT PRIMARY KEY,
                laboratory_id INT NOT NULL,
                name VARCHAR(200) NOT NULL,
                packaging_type VARCHAR(80) NOT NULL,
                content_per_package DECIMAL(12,3) NOT NULL DEFAULT 0,
                unit VARCHAR(30) NOT NULL DEFAULT '',
                sealed_packages INT NOT NULL DEFAULT 0,
                min_threshold DECIMAL(12,3) NOT NULL DEFAULT 0,
                reception_date DATE,
                expiration_date DATE,
                archived BOOLEAN NOT NULL DEFAULT FALSE,
                created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                CONSTRAINT fk_products_laboratory FOREIGN KEY (laboratory_id)
                    REFERENCES laboratories(id),
                CONSTRAINT chk_products_sealed CHECK (sealed_packages >= 0),
                CONSTRAINT chk_products_content CHECK (content_per_package >= 0)
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS opened_packages (
                id INT AUTO_INCREMENT PRIMARY KEY,
                product_id INT NOT NULL,
                remaining_quantity DECIMAL(12,3) NOT NULL,
                opened_date DATE NOT NULL DEFAULT (CURRENT_DATE),
                finished BOOLEAN NOT NULL DEFAULT FALSE,
                CONSTRAINT fk_opened_product FOREIGN KEY (product_id)
                    REFERENCES products(id),
                CONSTRAINT chk_opened_remaining CHECK (remaining_quantity >= 0)
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS tp_sessions (
                id INT AUTO_INCREMENT PRIMARY KEY,
                code VARCHAR(30) NOT NULL UNIQUE,
                laboratory_id INT NOT NULL,
                room_id INT NOT NULL,
                teacher VARCHAR(150) NOT NULL,
                student_group VARCHAR(80) NOT NULL,
                session_datetime DATETIME NOT NULL,
                status ENUM('SCHEDULED','OPEN','CLOSED') NOT NULL DEFAULT 'OPEN',
                created_by INT,
                created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                closed_at TIMESTAMP NULL,
                CONSTRAINT fk_sessions_laboratory FOREIGN KEY (laboratory_id)
                    REFERENCES laboratories(id),
                CONSTRAINT fk_sessions_room FOREIGN KEY (room_id)
                    REFERENCES rooms(id),
                CONSTRAINT fk_sessions_user FOREIGN KEY (created_by)
                    REFERENCES users(id)
            ) ENGINE=InnoDB
            """,
            """
            CREATE TABLE IF NOT EXISTS allocations (
                id INT AUTO_INCREMENT PRIMARY KEY,
                session_id INT NOT NULL,
                product_id INT NOT NULL,
                opened_package_id INT,
                quantity_before DECIMAL(12,3) NOT NULL DEFAULT 0,
                allocated_quantity DECIMAL(12,3) NOT NULL DEFAULT 0,
                returned_quantity DECIMAL(12,3),
                remaining_after DECIMAL(12,3),
                package_finished BOOLEAN NOT NULL DEFAULT FALSE,
                status ENUM('ALLOCATED','RETURNED') NOT NULL DEFAULT 'ALLOCATED',
                allocated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                returned_at TIMESTAMP NULL,
                CONSTRAINT fk_allocations_session FOREIGN KEY (session_id)
                    REFERENCES tp_sessions(id),
                CONSTRAINT fk_allocations_product FOREIGN KEY (product_id)
                    REFERENCES products(id),
                CONSTRAINT fk_allocations_package FOREIGN KEY (opened_package_id)
                    REFERENCES opened_packages(id),
                CONSTRAINT chk_allocations_quantities CHECK (
                    quantity_before >= 0 AND allocated_quantity >= 0
                    AND (returned_quantity IS NULL OR returned_quantity >= 0)
                    AND (remaining_after IS NULL OR remaining_after >= 0))
            ) ENGINE=InnoDB
            """
        };
        try (Statement statement = connection.createStatement()) {
            for (String table : tables) {
                statement.executeUpdate(table);
            }
        }
    }

    /**
     * Inserts the starter accounts and sample laboratory data exactly once.
     * A flag in app_settings remembers that seeding already happened, so
     * data the users later delete never comes back on the next launch.
     */
    private static void seedDefaults(Connection connection) throws SQLException {
        try (PreparedStatement check = connection.prepareStatement(
                "SELECT setting_value FROM app_settings WHERE setting_key = 'initial_data_seeded'");
             ResultSet result = check.executeQuery()) {
            if (result.next()) {
                return;
            }
        }
        boolean previousAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            seedUser(connection, "ayazaanouni", "ayazaanouni", "آية زعنوني", "ENGINEER");
            seedUser(connection, "israabenalia", "israabenalia", "إسراء بن علية", "TECHNICIAN");
            int technicianId = userId(connection, "israabenalia");

            execute(connection, "INSERT INTO laboratories (id, name, faculty, department) "
                    + "VALUES (1, 'مخبر الكيمياء 01', 'كلية العلوم', 'قسم الكيمياء') "
                    + "ON DUPLICATE KEY UPDATE id = id");

            // TP rooms
            execute(connection, "INSERT INTO rooms (id, laboratory_id, name, capacity, desks, equipment) VALUES "
                    + "(1, 1, 'قاعة TP كيمياء S2 - G03', 24, 12, 'ميزان، أجهزة تسخين، مغسلة'), "
                    + "(2, 1, 'قاعة TP كيمياء S3 - G01', 30, 15, 'مجهر، أجهزة قياس pH'), "
                    + "(3, 1, 'قاعة TP كيمياء S1 - G02', 20, 10, 'هود كيميائي، ميزان حساس') "
                    + "ON DUPLICATE KEY UPDATE id = id");

            // Products: sealed packages plus threshold and dates
            execute(connection, "INSERT INTO products "
                    + "(id, laboratory_id, name, packaging_type, content_per_package, unit, sealed_packages, "
                    + "min_threshold, reception_date, expiration_date) VALUES "
                    + "(1, 1, 'حمض الهيدروكلوريك (HCl)', 'قارورة', 1000, 'ml', 4, 1500, CURRENT_DATE - INTERVAL 60 DAY, CURRENT_DATE + INTERVAL 300 DAY), "
                    + "(2, 1, 'إيثانول 96%', 'قارورة', 1000, 'ml', 1, 2000, CURRENT_DATE - INTERVAL 90 DAY, CURRENT_DATE + INTERVAL 180 DAY), "
                    + "(3, 1, 'قفازات لاتكس (علبة)', 'علبة', 100, 'قطعة', 6, 200, CURRENT_DATE - INTERVAL 30 DAY, CURRENT_DATE + INTERVAL 500 DAY), "
                    + "(4, 1, 'هيدروكسيد الصوديوم (NaOH)', 'علبة', 500, 'g', 1, 800, CURRENT_DATE - INTERVAL 120 DAY, CURRENT_DATE + INTERVAL 240 DAY), "
                    + "(5, 1, 'كاشف فهلنغ', 'قارورة', 500, 'ml', 2, 300, CURRENT_DATE - INTERVAL 400 DAY, CURRENT_DATE - INTERVAL 15 DAY), "
                    + "(6, 1, 'أنابيب اختبار', 'بدون تغليف', 1, 'قطعة', 80, 50, CURRENT_DATE - INTERVAL 45 DAY, NULL) "
                    + "ON DUPLICATE KEY UPDATE id = id");

            // Opened packages with their remaining quantities
            execute(connection, "INSERT INTO opened_packages (id, product_id, remaining_quantity, opened_date) VALUES "
                    + "(1, 1, 350, CURRENT_DATE - INTERVAL 10 DAY), "
                    + "(2, 1, 120, CURRENT_DATE - INTERVAL 20 DAY), "
                    + "(3, 2, 250, CURRENT_DATE - INTERVAL 7 DAY), "
                    + "(4, 3, 40, CURRENT_DATE - INTERVAL 5 DAY), "
                    + "(5, 4, 180, CURRENT_DATE - INTERVAL 14 DAY), "
                    + "(6, 5, 90, CURRENT_DATE - INTERVAL 100 DAY) "
                    + "ON DUPLICATE KEY UPDATE id = id");

            // TP sessions: one closed, one open today, one scheduled
            try (PreparedStatement sessions = connection.prepareStatement(
                    "INSERT INTO tp_sessions (id, code, laboratory_id, room_id, teacher, student_group, "
                            + "session_datetime, status, created_by, closed_at) VALUES "
                            + "(1, 'TP-040', 1, 1, 'أ. محمد قاسمي', 'S2 - G03', CURRENT_DATE - INTERVAL 1 DAY + INTERVAL 9 HOUR, 'CLOSED', ?, CURRENT_DATE - INTERVAL 1 DAY + INTERVAL 12 HOUR), "
                            + "(2, 'TP-041', 1, 1, 'أ. محمد قاسمي', 'S2 - G03', CURRENT_DATE + INTERVAL 9 HOUR, 'OPEN', ?, NULL), "
                            + "(3, 'TP-042', 1, 2, 'أ. سارة منصوري', 'S3 - G01', CURRENT_DATE + INTERVAL 13 HOUR + INTERVAL 30 MINUTE, 'SCHEDULED', ?, NULL) "
                            + "ON DUPLICATE KEY UPDATE id = id")) {
                sessions.setInt(1, technicianId);
                sessions.setInt(2, technicianId);
                sessions.setInt(3, technicianId);
                sessions.executeUpdate();
            }

            // Allocations: closed session consumption + open session pending returns
            execute(connection, "INSERT INTO allocations "
                    + "(id, session_id, product_id, opened_package_id, quantity_before, allocated_quantity, "
                    + "returned_quantity, remaining_after, status, returned_at) VALUES "
                    + "(1, 1, 2, 3, 600, 350, NULL, 250, 'RETURNED', CURRENT_DATE - INTERVAL 1 DAY + INTERVAL 12 HOUR), "
                    + "(2, 2, 1, 1, 450, 100, NULL, NULL, 'ALLOCATED', NULL), "
                    + "(3, 2, 6, NULL, 80, 24, NULL, NULL, 'ALLOCATED', NULL) "
                    + "ON DUPLICATE KEY UPDATE id = id");

            execute(connection, "INSERT INTO app_settings (setting_key, setting_value) "
                    + "VALUES ('initial_data_seeded', 'true')");
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(previousAutoCommit);
        }
    }

    /** Loose products keep their stock as a plain count in sealed_packages. */
    private static void fixLooseStockOnce(Connection connection) throws SQLException {
        try (PreparedStatement check = connection.prepareStatement(
                "SELECT setting_value FROM app_settings WHERE setting_key = 'loose_stock_fixed'");
             ResultSet result = check.executeQuery()) {
            if (result.next()) {
                return;
            }
        }
        execute(connection, "UPDATE products SET packaging_type = 'بدون تغليف', "
                + "sealed_packages = 80 WHERE id = 6 AND sealed_packages = 0");
        execute(connection, "INSERT INTO app_settings (setting_key, setting_value) "
                + "VALUES ('loose_stock_fixed', 'true')");
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static int userId(Connection connection, String username) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM users WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Seed user missing: " + username);
                }
                return result.getInt(1);
            }
        }
    }

    private static void seedUser(Connection connection, String username, String password,
                                 String fullName, String role) throws SQLException {
        try (PreparedStatement check = connection.prepareStatement(
                "SELECT id FROM users WHERE username = ?")) {
            check.setString(1, username);
            try (ResultSet result = check.executeQuery()) {
                if (result.next()) {
                    return; // Account already exists: keep its current password.
                }
            }
        }
        String salt = PasswordUtil.newSalt();
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO users (username, password_hash, password_salt, full_name, role) "
                        + "VALUES (?, ?, ?, ?, ?)")) {
            insert.setString(1, username);
            insert.setString(2, PasswordUtil.hash(salt, password));
            insert.setString(3, salt);
            insert.setString(4, fullName);
            insert.setString(5, role);
            insert.executeUpdate();
        }
    }
}
