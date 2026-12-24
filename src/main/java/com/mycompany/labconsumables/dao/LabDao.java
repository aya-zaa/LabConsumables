package com.mycompany.labconsumables.dao;

import com.mycompany.labconsumables.db.Database;
import com.mycompany.labconsumables.model.Records;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * All database operations of the application: products and stock, rooms,
 * TP sessions, allocations and returns, alerts and consumption reports.
 */
public final class LabDao {

    private LabDao() {
    }

    // ---------- Products ----------

    public static List<Records.Product> products(boolean includeArchived) throws SQLException {
        String sql = "SELECT p.*, GROUP_CONCAT(op.remaining_quantity ORDER BY op.id) AS opened "
                + "FROM products p LEFT JOIN opened_packages op "
                + "ON op.product_id = p.id AND op.finished = FALSE "
                + (includeArchived ? "" : "WHERE p.archived = FALSE ")
                + "GROUP BY p.id ORDER BY p.archived, p.name";
        List<Records.Product> result = new ArrayList<>();
        try (Connection c = Database.connect();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(readProduct(rs));
            }
        }
        return result;
    }

    public static Optional<Records.Product> product(int id) throws SQLException {
        return products(true).stream().filter(p -> p.id() == id).findFirst();
    }

    private static Records.Product readProduct(ResultSet rs) throws SQLException {
        List<BigDecimal> opened = new ArrayList<>();
        String joined = rs.getString("opened");
        if (joined != null && !joined.isBlank()) {
            for (String part : joined.split(",")) {
                opened.add(new BigDecimal(part.trim()));
            }
        }
        Date reception = rs.getDate("reception_date");
        Date expiration = rs.getDate("expiration_date");
        return new Records.Product(
                rs.getInt("id"), rs.getInt("laboratory_id"), rs.getString("name"),
                rs.getString("packaging_type"), rs.getBigDecimal("content_per_package"),
                rs.getString("unit"), rs.getInt("sealed_packages"),
                rs.getBigDecimal("min_threshold"),
                reception == null ? null : reception.toLocalDate(),
                expiration == null ? null : expiration.toLocalDate(),
                rs.getBoolean("archived"), opened);
    }

    public static void saveProduct(Integer id, String name, String packaging, BigDecimal content,
                                   String unit, int sealed, BigDecimal threshold,
                                   LocalDate reception, LocalDate expiration) throws SQLException {
        String sql = id == null
                ? "INSERT INTO products (laboratory_id, name, packaging_type, content_per_package, "
                        + "unit, sealed_packages, min_threshold, reception_date, expiration_date) "
                        + "VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?)"
                : "UPDATE products SET name = ?, packaging_type = ?, content_per_package = ?, "
                        + "unit = ?, sealed_packages = ?, min_threshold = ?, reception_date = ?, "
                        + "expiration_date = ? WHERE id = ?";
        try (Connection c = Database.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, packaging);
            ps.setBigDecimal(3, content);
            ps.setString(4, unit);
            ps.setInt(5, sealed);
            ps.setBigDecimal(6, threshold);
            ps.setDate(7, reception == null ? null : Date.valueOf(reception));
            ps.setDate(8, expiration == null ? null : Date.valueOf(expiration));
            if (id != null) {
                ps.setInt(9, id);
            }
            ps.executeUpdate();
        }
    }

    public static void archiveProduct(int id, boolean archived) throws SQLException {
        update("UPDATE products SET archived = ? WHERE id = ?", archived, id);
    }

    public static List<Integer> openedPackageIds(int productId) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        try (Connection c = Database.connect();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id FROM opened_packages WHERE product_id = ? AND finished = FALSE ORDER BY id")) {
            ps.setInt(1, productId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt(1));
                }
            }
        }
        return ids;
    }

    public static void markPackageFinished(int openedPackageId) throws SQLException {
        update("UPDATE opened_packages SET finished = TRUE, remaining_quantity = 0 WHERE id = ?",
                openedPackageId);
    }

    // ---------- Rooms and laboratories ----------

    public static List<Records.Laboratory> laboratories() throws SQLException {
        List<Records.Laboratory> result = new ArrayList<>();
        try (Connection c = Database.connect();
             PreparedStatement ps = c.prepareStatement("SELECT id, name FROM laboratories ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(new Records.Laboratory(rs.getInt(1), rs.getString(2)));
            }
        }
        return result;
    }

    public static List<Records.Room> rooms(boolean includeArchived) throws SQLException {
        String sql = "SELECT r.*, l.name AS lab_name FROM rooms r "
                + "JOIN laboratories l ON l.id = r.laboratory_id "
                + (includeArchived ? "" : "WHERE r.archived = FALSE ")
                + "ORDER BY r.archived, r.name";
        List<Records.Room> result = new ArrayList<>();
        try (Connection c = Database.connect();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(new Records.Room(rs.getInt("id"), rs.getInt("laboratory_id"),
                        rs.getString("name"), rs.getString("lab_name"), rs.getInt("capacity"),
                        rs.getInt("desks"), rs.getString("equipment"), rs.getBoolean("archived")));
            }
        }
        return result;
    }

    public static void saveRoom(Integer id, int laboratoryId, String name, int capacity,
                                int desks, String equipment) throws SQLException {
        String sql = id == null
                ? "INSERT INTO rooms (laboratory_id, name, capacity, desks, equipment) VALUES (?, ?, ?, ?, ?)"
                : "UPDATE rooms SET laboratory_id = ?, name = ?, capacity = ?, desks = ?, equipment = ? WHERE id = ?";
        try (Connection c = Database.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, laboratoryId);
            ps.setString(2, name);
            ps.setInt(3, capacity);
            ps.setInt(4, desks);
            ps.setString(5, equipment);
            if (id != null) {
                ps.setInt(6, id);
            }
            ps.executeUpdate();
        }
    }

    public static void archiveRoom(int id) throws SQLException {
        update("UPDATE rooms SET archived = TRUE WHERE id = ?", id);
    }

    // ---------- Sessions ----------

    public static List<Records.LabSession> sessions() throws SQLException {
        String sql = "SELECT s.*, r.name AS room_name FROM tp_sessions s "
                + "JOIN rooms r ON r.id = s.room_id ORDER BY s.session_datetime DESC";
        List<Records.LabSession> result = new ArrayList<>();
        try (Connection c = Database.connect();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(readSession(rs));
            }
        }
        return result;
    }

    private static Records.LabSession readSession(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("session_datetime");
        return new Records.LabSession(rs.getInt("id"), rs.getString("code"), rs.getInt("room_id"),
                rs.getString("room_name"), rs.getString("teacher"), rs.getString("student_group"),
                ts == null ? null : ts.toLocalDateTime(), rs.getString("status"));
    }

    public static Optional<Records.LabSession> latestOpenSession() throws SQLException {
        return sessions().stream().filter(s -> "OPEN".equals(s.status())).findFirst();
    }

    public static String createSession(LocalDateTime dateTime, String teacher, String group,
                                       int roomId, Integer createdBy) throws SQLException {
        try (Connection c = Database.connect()) {
            int next = 1;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COALESCE(MAX(CAST(SUBSTRING(code, 4) AS UNSIGNED)), 0) + 1 FROM tp_sessions");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    next = rs.getInt(1);
                }
            }
            String code = String.format("TP-%03d", next);
            String status = dateTime.isAfter(LocalDateTime.now()) ? "SCHEDULED" : "OPEN";
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO tp_sessions (code, laboratory_id, room_id, teacher, student_group, "
                            + "session_datetime, status, created_by) VALUES (?, 1, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, code);
                ps.setInt(2, roomId);
                ps.setString(3, teacher);
                ps.setString(4, group);
                ps.setTimestamp(5, Timestamp.valueOf(dateTime));
                ps.setString(6, status);
                if (createdBy == null) {
                    ps.setNull(7, java.sql.Types.INTEGER);
                } else {
                    ps.setInt(7, createdBy);
                }
                ps.executeUpdate();
            }
            return code;
        }
    }

    public static void openSession(int sessionId) throws SQLException {
        update("UPDATE tp_sessions SET status = 'OPEN' WHERE id = ? AND status = 'SCHEDULED'", sessionId);
    }

    // ---------- Allocations and returns ----------

    /**
     * Allocates a product to an open session. For packaged products the
     * technician either uses an opened package or opens a sealed one
     * (sealed count decreases and a new opened package is created).
     * For loose products the allocated quantity leaves the stock at once
     * and comes back when the return is registered.
     */
    public static void allocate(int sessionId, Records.Product product, boolean openNewPackage,
                                BigDecimal quantity) throws SQLException {
        try (Connection c = Database.connect()) {
            c.setAutoCommit(false);
            try {
                Integer packageId = null;
                BigDecimal before;
                if (product.isLoose()) {
                    before = BigDecimal.valueOf(product.sealedPackages());
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE products SET sealed_packages = sealed_packages - ? WHERE id = ?")) {
                        ps.setInt(1, quantity.intValueExact());
                        ps.setInt(2, product.id());
                        ps.executeUpdate();
                    }
                } else if (openNewPackage) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE products SET sealed_packages = sealed_packages - 1 WHERE id = ?")) {
                        ps.setInt(1, product.id());
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO opened_packages (product_id, remaining_quantity) VALUES (?, ?)",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setInt(1, product.id());
                        ps.setBigDecimal(2, product.contentPerPackage());
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            keys.next();
                            packageId = keys.getInt(1);
                        }
                    }
                    before = product.contentPerPackage();
                } else {
                    List<Integer> ids = openedPackageIds(product.id());
                    if (ids.isEmpty()) {
                        throw new SQLException("No opened package available");
                    }
                    packageId = ids.get(0);
                    before = product.openedRemaining().get(0);
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO allocations (session_id, product_id, opened_package_id, "
                                + "quantity_before, allocated_quantity) VALUES (?, ?, ?, ?, ?)")) {
                    ps.setInt(1, sessionId);
                    ps.setInt(2, product.id());
                    if (packageId == null) {
                        ps.setNull(3, java.sql.Types.INTEGER);
                    } else {
                        ps.setInt(3, packageId);
                    }
                    ps.setBigDecimal(4, before);
                    ps.setBigDecimal(5, quantity);
                    ps.executeUpdate();
                }
                updateIn(c, "UPDATE tp_sessions SET status = 'OPEN' WHERE id = ? AND status = 'SCHEDULED'",
                        sessionId);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public static List<Records.Allocation> pendingAllocations(Integer sessionId) throws SQLException {
        String sql = "SELECT a.*, s.code AS session_code, p.name AS product_name, p.unit, "
                + "p.packaging_type FROM allocations a "
                + "JOIN tp_sessions s ON s.id = a.session_id "
                + "JOIN products p ON p.id = a.product_id "
                + "WHERE a.status = 'ALLOCATED' "
                + (sessionId == null ? "" : "AND a.session_id = ? ")
                + "ORDER BY s.code, p.name";
        List<Records.Allocation> result = new ArrayList<>();
        try (Connection c = Database.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (sessionId != null) {
                ps.setInt(1, sessionId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String packaging = rs.getString("packaging_type");
                    boolean loose = packaging.contains("بدون") || packaging.contains("سائب");
                    int pkg = rs.getInt("opened_package_id");
                    result.add(new Records.Allocation(rs.getInt("id"), rs.getInt("session_id"),
                            rs.getString("session_code"), rs.getInt("product_id"),
                            rs.getString("product_name"), rs.getString("unit"),
                            rs.wasNull() ? null : pkg, rs.getBigDecimal("quantity_before"),
                            rs.getBigDecimal("allocated_quantity"), loose));
                }
            }
        }
        return result;
    }

    /**
     * Registers the return of one allocation. For packaged products
     * {@code value} is the remaining quantity in the package; for loose
     * products it is the returned quantity, which goes back to stock.
     * Closes the session when nothing is pending any more.
     */
    public static void registerReturn(Records.Allocation allocation, BigDecimal value,
                                      boolean packageFinished) throws SQLException {
        try (Connection c = Database.connect()) {
            c.setAutoCommit(false);
            try {
                if (allocation.loose()) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE products SET sealed_packages = sealed_packages + ? WHERE id = ?")) {
                        ps.setInt(1, value.intValueExact());
                        ps.setInt(2, allocation.productId());
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE allocations SET returned_quantity = ?, status = 'RETURNED', "
                                    + "returned_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                        ps.setBigDecimal(1, value);
                        ps.setInt(2, allocation.id());
                        ps.executeUpdate();
                    }
                } else {
                    boolean finished = packageFinished || value.compareTo(BigDecimal.ZERO) == 0;
                    if (allocation.openedPackageId() != null) {
                        try (PreparedStatement ps = c.prepareStatement(
                                "UPDATE opened_packages SET remaining_quantity = ?, finished = ? WHERE id = ?")) {
                            ps.setBigDecimal(1, finished ? BigDecimal.ZERO : value);
                            ps.setBoolean(2, finished);
                            ps.setInt(3, allocation.openedPackageId());
                            ps.executeUpdate();
                        }
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE allocations SET remaining_after = ?, package_finished = ?, "
                                    + "status = 'RETURNED', returned_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                        ps.setBigDecimal(1, value);
                        ps.setBoolean(2, finished);
                        ps.setInt(3, allocation.id());
                        ps.executeUpdate();
                    }
                }
                int pending;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT COUNT(*) FROM allocations WHERE session_id = ? AND status = 'ALLOCATED'")) {
                    ps.setInt(1, allocation.sessionId());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        pending = rs.getInt(1);
                    }
                }
                if (pending == 0) {
                    updateIn(c, "UPDATE tp_sessions SET status = 'CLOSED', "
                            + "closed_at = CURRENT_TIMESTAMP WHERE id = ?", allocation.sessionId());
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    // ---------- Alerts, reports, dashboard ----------

    public static List<Records.Alert> alerts(boolean expiryOnly) throws SQLException {
        List<Records.Alert> result = new ArrayList<>();
        for (Records.Product p : products(false)) {
            boolean expired = p.isExpired();
            boolean expiringSoon = p.expirationDate() != null && !expired
                    && !p.expirationDate().isAfter(LocalDate.now().plusDays(30));
            if (expiryOnly) {
                if (expired) {
                    result.add(new Records.Alert(p.id(), p.name(), "expired", p.totalStock(),
                            p.unit(), p.minThreshold(), p.expirationDate()));
                } else if (expiringSoon) {
                    result.add(new Records.Alert(p.id(), p.name(), "expiring", p.totalStock(),
                            p.unit(), p.minThreshold(), p.expirationDate()));
                }
            } else if (p.isLow()) {
                result.add(new Records.Alert(p.id(), p.name(), "low", p.totalStock(),
                        p.unit(), p.minThreshold(), p.expirationDate()));
            }
        }
        return result;
    }

    public static List<Records.ReportRow> consumptionReport() throws SQLException {
        String sql = "SELECT s.session_datetime, p.name AS product_name, s.code, s.teacher, "
                + "s.student_group, r.name AS room_name, p.unit, p.packaging_type, "
                + "a.quantity_before, a.remaining_after, a.allocated_quantity, a.returned_quantity "
                + "FROM allocations a JOIN tp_sessions s ON s.id = a.session_id "
                + "JOIN products p ON p.id = a.product_id JOIN rooms r ON r.id = s.room_id "
                + "WHERE a.status = 'RETURNED' ORDER BY s.session_datetime DESC";
        List<Records.ReportRow> result = new ArrayList<>();
        try (Connection c = Database.connect();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String packaging = rs.getString("packaging_type");
                boolean loose = packaging.contains("بدون") || packaging.contains("سائب");
                BigDecimal consumed;
                if (loose) {
                    BigDecimal returned = rs.getBigDecimal("returned_quantity");
                    consumed = rs.getBigDecimal("allocated_quantity")
                            .subtract(returned == null ? BigDecimal.ZERO : returned);
                } else {
                    BigDecimal after = rs.getBigDecimal("remaining_after");
                    consumed = rs.getBigDecimal("quantity_before")
                            .subtract(after == null ? BigDecimal.ZERO : after);
                }
                Timestamp ts = rs.getTimestamp("session_datetime");
                result.add(new Records.ReportRow(ts == null ? null : ts.toLocalDateTime(),
                        rs.getString("product_name"), rs.getString("code"), rs.getString("teacher"),
                        rs.getString("student_group"), rs.getString("room_name"), consumed,
                        rs.getString("unit")));
            }
        }
        return result;
    }

    public static Records.DashboardStats dashboardStats() throws SQLException {
        int alertCount = alerts(false).size() + alerts(true).size();
        int open = 0;
        int today = 0;
        for (Records.LabSession s : sessions()) {
            if ("OPEN".equals(s.status())) {
                open++;
            }
            if (s.dateTime() != null && s.dateTime().toLocalDate().equals(LocalDate.now())) {
                today++;
            }
        }
        int opened = 0;
        List<Records.Product> products = products(false);
        for (Records.Product p : products) {
            opened += p.openedRemaining().size();
        }
        return new Records.DashboardStats(alertCount, open, opened, products.size(), today,
                pendingAllocations(null).size());
    }

    // ---------- helpers ----------

    private static void update(String sql, Object... params) throws SQLException {
        try (Connection c = Database.connect()) {
            updateIn(c, sql, params);
        }
    }

    private static void updateIn(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
        }
    }
}
