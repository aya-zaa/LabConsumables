package com.mycompany.labconsumables.view;

import com.mycompany.labconsumables.dao.LabDao;
import com.mycompany.labconsumables.model.Records;
import com.mycompany.labconsumables.util.AppDialog;
import com.mycompany.labconsumables.util.I18n;
import com.mycompany.labconsumables.util.Session;
import java.awt.Component;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/**
 * Wiring between the GUI Builder forms and the database layer.
 * The forms themselves stay editable in the NetBeans Design tab;
 * this class only fills tables, reacts to buttons and validates input.
 */
public final class UiLogic {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] PACKAGING = {"قارورة", "علبة", "كيس", "بدون تغليف"};

    private UiLogic() {
    }

    // ---------- shared helpers ----------

    private static String tr(String key) {
        return I18n.tr(key);
    }

    private static void error(Component parent, String message) {
        AppDialog.error(parent, message);
    }

    private static void dbError(Component parent, SQLException e) {
        error(parent, tr("common.dbError") + "\n" + e.getMessage());
    }

    private static void info(Component parent, String message) {
        AppDialog.info(parent, message);
    }

    private static boolean confirm(Component parent, String message) {
        return AppDialog.confirm(parent, message);
    }

    private static String fmt(BigDecimal value) {
        if (value == null) {
            return "—";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private static String statusText(Records.Product p) {
        if (p.archived()) {
            return tr("prod.archived");
        }
        if (p.isExpired()) {
            return tr("prod.expired");
        }
        if (p.isLow()) {
            return tr("prod.low");
        }
        return tr("prod.ok");
    }

    private static String sessionStatus(String status) {
        return switch (status) {
            case "OPEN" -> tr("sess.statusOpen");
            case "CLOSED" -> tr("sess.statusClosed");
            default -> tr("sess.statusScheduled");
        };
    }

    private static DefaultTableModel model(JTable table) {
        return (DefaultTableModel) table.getModel();
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> ids(JTable table) {
        Object value = table.getClientProperty("rowIds");
        if (value == null) {
            List<Integer> list = new ArrayList<>();
            table.putClientProperty("rowIds", list);
            return list;
        }
        return (List<Integer>) value;
    }

    private static Integer selectedId(JTable table) {
        int row = table.getSelectedRow();
        if (row < 0 || row >= ids(table).size()) {
            return null;
        }
        return ids(table).get(row);
    }

    private static void refreshOnShow(JPanel panel, Runnable refresh) {
        panel.putClientProperty("panelRefresh", refresh);
        panel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                refresh.run();
            }
        });
        I18n.addListener(refresh);
        refresh.run();
    }

    private static void onTextChange(JTextField field, Runnable action) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                action.run();
            }
        });
    }

    private static BigDecimal parseDecimal(Component parent, JTextField field, String labelKey) {
        String text = field.getText().trim().replace(',', '.');
        if (text.isEmpty()) {
            error(parent, tr("common.required") + " " + tr(labelKey));
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(text);
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                error(parent, tr("common.negative") + " " + tr(labelKey));
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            error(parent, tr("common.invalidNumber") + " " + tr(labelKey));
            return null;
        }
    }

    private static Integer parseInt(Component parent, JTextField field, String labelKey) {
        BigDecimal value = parseDecimal(parent, field, labelKey);
        if (value == null) {
            return null;
        }
        if (value.stripTrailingZeros().scale() > 0) {
            error(parent, tr("common.invalidNumber") + " " + tr(labelKey));
            return null;
        }
        return value.intValue();
    }

    private static LocalDate parseDate(Component parent, JTextField field, String labelKey) {
        String text = field.getText().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            error(parent, tr("common.invalidDate") + " " + tr(labelKey));
            return LocalDate.MIN;
        }
    }

    /** Re-runs the refresh that wire...() registered for this panel. */
    public static void refreshPanel(JPanel panel) {
        Object refresh = panel.getClientProperty("panelRefresh");
        if (refresh instanceof Runnable runnable) {
            runnable.run();
        }
    }

    public static java.awt.Frame frameOf(Component component) {
        return (java.awt.Frame) SwingUtilities.getWindowAncestor(component);
    }

    public static void showCard(Component component, String card) {
        java.awt.Window window = SwingUtilities.getWindowAncestor(component);
        if (window instanceof MainDashboardFrame main) {
            main.showCard(card);
        }
    }

    // ---------- engineer dashboard ----------

    public static void wireEngineerDashboard(JPanel panel, JTable tblRecent, JLabel cardAlertsValue,
                                             JLabel cardOpenSessionsValue, JLabel cardOpenedValue,
                                             JLabel cardProductsValue, JLabel lblQA1, JLabel lblQA2,
                                             JLabel lblQA3, JButton btnRecentAll) {
        refreshOnShow(panel, () -> {
            try {
                Records.DashboardStats stats = LabDao.dashboardStats();
                cardAlertsValue.setText(String.valueOf(stats.alerts()));
                cardOpenSessionsValue.setText(String.valueOf(stats.openSessions()));
                cardOpenedValue.setText(String.valueOf(stats.openedPackages()));
                cardProductsValue.setText(String.valueOf(stats.totalProducts()));
                DefaultTableModel model = model(tblRecent);
                model.setRowCount(0);
                ids(tblRecent).clear();
                for (Records.LabSession s : LabDao.sessions()) {
                    if (model.getRowCount() >= 5) {
                        break;
                    }
                    model.addRow(new Object[]{s.code(),
                            s.dateTime() == null ? "—" : s.dateTime().format(DATE_TIME),
                            s.teacher(), s.studentGroup(), sessionStatus(s.status())});
                    ids(tblRecent).add(s.id());
                }
                List<Records.Alert> all = new ArrayList<>();
                all.addAll(LabDao.alerts(true));
                all.addAll(LabDao.alerts(false));
                JLabel[] labels = {lblQA1, lblQA2, lblQA3};
                for (int i = 0; i < labels.length; i++) {
                    if (i < all.size()) {
                        Records.Alert a = all.get(i);
                        labels[i].setVisible(true);
                        labels[i].setText("<html><b>" + a.productName() + "</b><br>"
                                + alertReason(a) + "</html>");
                    } else {
                        labels[i].setVisible(false);
                    }
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        });
    }

    /** "View all" on the engineer dashboard: open the TP sessions panel. */
    public static void engineerRecentAll(JPanel panel) {
        showCard(panel, "sessions");
    }

    private static String alertReason(Records.Alert a) {
        return switch (a.reasonKey()) {
            case "expired" -> tr("alerts.reasonExpired") + " " + a.expirationDate();
            case "expiring" -> tr("alerts.reasonExpiring") + " " + a.expirationDate();
            default -> tr("alerts.reasonLow") + " (" + fmt(a.threshold()) + " " + a.unit() + ")";
        };
    }

    // ---------- products ----------

    public static void wireProducts(JPanel panel, JTable table, JComboBox<String> cmbStatus,
                                    JTextField txtSearch, JButton btnAdd, JButton btnEdit,
                                    JButton btnArchive) {
        Runnable refresh = () -> {
            try {
                int filter = cmbStatus.getSelectedIndex();
                String search = txtSearch.getText().trim().toLowerCase();
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.Product p : LabDao.products(true)) {
                    boolean matches = switch (filter) {
                        case 1 -> !p.archived() && !p.isExpired() && !p.isLow();
                        case 2 -> !p.archived() && p.isLow() && !p.isExpired();
                        case 3 -> !p.archived() && p.isExpired();
                        case 4 -> p.archived();
                        default -> !p.archived();
                    };
                    if (!matches || (!search.isEmpty()
                            && !p.name().toLowerCase().contains(search))) {
                        continue;
                    }
                    StringBuilder opened = new StringBuilder();
                    for (BigDecimal remaining : p.openedRemaining()) {
                        if (!opened.isEmpty()) {
                            opened.append(" / ");
                        }
                        opened.append(fmt(remaining)).append(' ').append(p.unit());
                    }
                    model.addRow(new Object[]{"P-" + p.id(), p.name(), p.packagingType(),
                            p.isLoose() ? "—" : fmt(p.contentPerPackage()) + " " + p.unit(),
                            p.sealedPackages(), opened.isEmpty() ? "—" : opened.toString(),
                            fmt(p.totalStock()) + " " + p.unit(),
                            p.expirationDate() == null ? "—" : p.expirationDate().toString(),
                            statusText(p)});
                    ids(table).add(p.id());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        onTextChange(txtSearch, refresh);
        refreshOnShow(panel, refresh);
    }

    public static void productsAdd(JPanel panel) {
        ProductDialog dialog = new ProductDialog(frameOf(panel));
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void productsEdit(JPanel panel, JTable table) {
        Integer id = selectedId(table);
        if (id == null) {
            error(panel, tr("common.selectRow"));
            return;
        }
        ProductDialog dialog = new ProductDialog(frameOf(panel));
        loadProduct(dialog, id);
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void productsArchive(JPanel panel, JTable table) {
        Integer id = selectedId(table);
        if (id == null) {
            error(panel, tr("common.selectRow"));
            return;
        }
        if (!confirm(panel, tr("prod.archiveConfirm"))) {
            return;
        }
        try {
            LabDao.archiveProduct(id, true);
            refreshPanel(panel);
        } catch (SQLException ex) {
            dbError(panel, ex);
        }
    }

    // ---------- rooms ----------

    public static void wireRooms(JPanel panel, JTable table, JButton btnAdd, JButton btnEdit,
                                 JButton btnArchive) {
        Runnable refresh = () -> {
            try {
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.Room r : LabDao.rooms(false)) {
                    model.addRow(new Object[]{r.name(), r.laboratoryName(),
                            r.capacity() + " " + tr("rooms.students"), r.desks(),
                            r.equipment() == null ? "" : r.equipment()});
                    ids(table).add(r.id());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        refreshOnShow(panel, refresh);
    }

    public static void roomsAdd(JPanel panel) {
        RoomDialog dialog = new RoomDialog(frameOf(panel));
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void roomsEdit(JPanel panel, JTable table) {
        Integer id = selectedId(table);
        if (id == null) {
            error(panel, tr("common.selectRow"));
            return;
        }
        RoomDialog dialog = new RoomDialog(frameOf(panel));
        loadRoom(dialog, id);
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void roomsArchive(JPanel panel, JTable table) {
        Integer id = selectedId(table);
        if (id == null) {
            error(panel, tr("common.selectRow"));
            return;
        }
        if (!confirm(panel, tr("rooms.archiveConfirm"))) {
            return;
        }
        try {
            LabDao.archiveRoom(id);
            refreshPanel(panel);
        } catch (SQLException ex) {
            dbError(panel, ex);
        }
    }

    // ---------- sessions ----------

    public static void wireSessions(JPanel panel, JTable table, JComboBox<String> cmbFilter,
                                    JButton btnNew, JButton btnAllocate, JButton btnClose) {
        Runnable refresh = () -> {
            try {
                int filter = cmbFilter.getSelectedIndex();
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.LabSession s : LabDao.sessions()) {
                    if (filter == 1 && !"OPEN".equals(s.status())) {
                        continue;
                    }
                    if (filter == 2 && !"CLOSED".equals(s.status())) {
                        continue;
                    }
                    model.addRow(new Object[]{s.code(),
                            s.dateTime() == null ? "—" : s.dateTime().format(DATE_TIME),
                            s.teacher(), s.studentGroup(), s.roomName(), sessionStatus(s.status())});
                    ids(table).add(s.id());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        refreshOnShow(panel, refresh);
    }

    public static void sessionsNew(JPanel panel) {
        SessionDialog dialog = new SessionDialog(frameOf(panel));
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void sessionsAllocate(JPanel panel, JTable table) {
        Integer id = selectedId(table);
        AllocateDialog dialog = new AllocateDialog(frameOf(panel));
        if (id != null) {
            setAllocateSession(dialog, id);
        }
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void sessionsClose(JPanel panel, JTable table) {
        Integer id = selectedId(table);
        CloseSessionDialog dialog = new CloseSessionDialog(frameOf(panel));
        if (id != null) {
            setCloseSession(dialog, id);
        }
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    // ---------- alerts & reports ----------

    public static void wireAlertsReports(JPanel panel, JTable tblAlerts, JButton btnLow,
                                         JButton btnExpiry, JTable tblReport,
                                         JComboBox<String> cmbGroup, JButton btnPrint) {
        boolean[] expiryMode = {false};
        Runnable refreshAlerts = () -> {
            try {
                List<Records.Alert> low = LabDao.alerts(false);
                List<Records.Alert> expiry = LabDao.alerts(true);
                btnLow.setText(tr("alerts.lowTabBase") + " (" + low.size() + ")");
                btnExpiry.setText(tr("alerts.expiryTabBase") + " (" + expiry.size() + ")");
                DefaultTableModel model = model(tblAlerts);
                model.setRowCount(0);
                ids(tblAlerts).clear();
                for (Records.Alert a : expiryMode[0] ? expiry : low) {
                    model.addRow(new Object[]{"P-" + a.productId(), a.productName(), alertReason(a),
                            fmt(a.totalStock()) + " " + a.unit()});
                    ids(tblAlerts).add(a.productId());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        Runnable refreshReport = () -> {
            try {
                List<Records.ReportRow> rows = new ArrayList<>(LabDao.consumptionReport());
                int group = cmbGroup.getSelectedIndex();
                rows.sort((a, b) -> switch (group) {
                    case 1 -> a.teacher().compareTo(b.teacher());
                    case 2 -> a.studentGroup().compareTo(b.studentGroup());
                    case 3 -> a.roomName().compareTo(b.roomName());
                    default -> a.productName().compareTo(b.productName());
                });
                DefaultTableModel model = model(tblReport);
                model.setRowCount(0);
                ids(tblReport).clear();
                for (Records.ReportRow r : rows) {
                    model.addRow(new Object[]{
                            r.dateTime() == null ? "—" : r.dateTime().format(DATE_TIME),
                            r.productName(), r.sessionCode(), r.teacher(), r.studentGroup(),
                            r.roomName(), fmt(r.consumed()) + " " + r.unit()});
                    ids(tblReport).add(0);
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        panel.putClientProperty("alertsExpiryMode", expiryMode);
        panel.putClientProperty("alertsRefresh", refreshAlerts);
        panel.putClientProperty("reportRefresh", refreshReport);
        refreshOnShow(panel, () -> {
            refreshAlerts.run();
            refreshReport.run();
        });
    }

    public static void alertsShowLow(JPanel panel) {
        // Guard: combo handlers can fire while the form is still being
        // built (i18n bindings), before wireAlertsReports has run.
        boolean[] expiryMode = (boolean[]) panel.getClientProperty("alertsExpiryMode");
        Object refresh = panel.getClientProperty("alertsRefresh");
        if (expiryMode == null || !(refresh instanceof Runnable runnable)) {
            return;
        }
        expiryMode[0] = false;
        runnable.run();
    }

    public static void alertsShowExpiry(JPanel panel) {
        boolean[] expiryMode = (boolean[]) panel.getClientProperty("alertsExpiryMode");
        Object refresh = panel.getClientProperty("alertsRefresh");
        if (expiryMode == null || !(refresh instanceof Runnable runnable)) {
            return;
        }
        expiryMode[0] = true;
        runnable.run();
    }

    public static void reportGroupChanged(JPanel panel) {
        Object refresh = panel.getClientProperty("reportRefresh");
        if (refresh instanceof Runnable runnable) {
            runnable.run();
        }
    }

    public static void exportReport(Component parent, JTable table) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("consumption-report.csv"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try (FileWriter writer = new FileWriter(chooser.getSelectedFile(),
                java.nio.charset.StandardCharsets.UTF_8)) {
            writer.write('﻿');
            DefaultTableModel model = model(table);
            for (int col = 0; col < model.getColumnCount(); col++) {
                writer.write(model.getColumnName(col) + (col + 1 < model.getColumnCount() ? ";" : "\n"));
            }
            for (int row = 0; row < model.getRowCount(); row++) {
                for (int col = 0; col < model.getColumnCount(); col++) {
                    Object value = model.getValueAt(row, col);
                    writer.write((value == null ? "" : value.toString())
                            + (col + 1 < model.getColumnCount() ? ";" : "\n"));
                }
            }
            info(parent, tr("reports.exported"));
        } catch (IOException e) {
            error(parent, tr("reports.exportError"));
        }
    }

    // ---------- technician dashboard ----------

    public static void wireTechDashboard(JPanel panel, JTable table, JLabel cardOpenValue,
                                         JLabel cardTodayValue, JLabel cardReturnsValue,
                                         JLabel cardOpenedValue, JButton btnNew,
                                         JButton btnAllocate, JButton btnClose) {
        Runnable refresh = () -> {
            try {
                Records.DashboardStats stats = LabDao.dashboardStats();
                cardOpenValue.setText(String.valueOf(stats.openSessions()));
                cardTodayValue.setText(String.valueOf(stats.todaySessions()));
                cardReturnsValue.setText(String.valueOf(stats.pendingReturns()));
                cardOpenedValue.setText(String.valueOf(stats.openedPackages()));
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.LabSession s : LabDao.sessions()) {
                    if (s.dateTime() == null
                            || !s.dateTime().toLocalDate().equals(LocalDate.now())) {
                        continue;
                    }
                    model.addRow(new Object[]{s.code(),
                            s.dateTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                            s.teacher(), s.studentGroup(), s.roomName(), sessionStatus(s.status())});
                    ids(table).add(s.id());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        refreshOnShow(panel, refresh);
    }

    public static void techNewSession(JPanel panel) {
        new SessionDialog(frameOf(panel)).setVisible(true);
        refreshPanel(panel);
    }

    public static void techAllocate(JPanel panel) {
        new AllocateDialog(frameOf(panel)).setVisible(true);
        refreshPanel(panel);
    }

    public static void techClose(JPanel panel) {
        new CloseSessionDialog(frameOf(panel)).setVisible(true);
        refreshPanel(panel);
    }

    // ---------- packages ----------

    public static void wirePackages(JPanel panel, JTable table, JComboBox<String> cmbFilter,
                                    JTextField txtSearch, JButton btnAllocate, JButton btnFinished) {
        Runnable refresh = () -> {
            try {
                int filter = cmbFilter.getSelectedIndex();
                String search = txtSearch.getText().trim().toLowerCase();
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.Product p : LabDao.products(false)) {
                    boolean matches = switch (filter) {
                        case 1 -> !p.openedRemaining().isEmpty();
                        case 2 -> p.sealedPackages() > 0;
                        case 3 -> p.totalStock().compareTo(BigDecimal.ZERO) == 0;
                        default -> true;
                    };
                    if (!matches || (!search.isEmpty()
                            && !p.name().toLowerCase().contains(search))) {
                        continue;
                    }
                    StringBuilder opened = new StringBuilder();
                    for (BigDecimal remaining : p.openedRemaining()) {
                        if (!opened.isEmpty()) {
                            opened.append(" / ");
                        }
                        opened.append(fmt(remaining)).append(' ').append(p.unit());
                    }
                    model.addRow(new Object[]{p.name(), p.packagingType(),
                            p.isLoose() ? "—" : fmt(p.contentPerPackage()) + " " + p.unit(),
                            opened.isEmpty() ? "—" : opened.toString(), p.sealedPackages(),
                            fmt(p.totalStock()) + " " + p.unit(), statusText(p)});
                    ids(table).add(p.id());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        onTextChange(txtSearch, refresh);
        refreshOnShow(panel, refresh);
    }

    public static void packagesAllocate(JPanel panel, JTable table) {
        AllocateDialog dialog = new AllocateDialog(frameOf(panel));
        Integer productId = selectedId(table);
        if (productId != null) {
            setAllocateProduct(dialog, productId);
        }
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void packagesMarkFinished(JPanel panel, JTable table) {
        Integer productId = selectedId(table);
        if (productId == null) {
            error(panel, tr("common.selectRow"));
            return;
        }
        try {
            List<Integer> packageIds = LabDao.openedPackageIds(productId);
            Records.Product product = LabDao.product(productId).orElse(null);
            if (packageIds.isEmpty() || product == null) {
                error(panel, tr("pkg.noOpened"));
                return;
            }
            String[] options = new String[packageIds.size()];
            for (int i = 0; i < options.length; i++) {
                options[i] = fmt(product.openedRemaining().get(i)) + " " + product.unit();
            }
            String choice = AppDialog.choose(panel, tr("pkg.markFinished"),
                    tr("pkg.chooseFinished"), options);
            if (choice == null) {
                return;
            }
            int index = List.of(options).indexOf(choice);
            LabDao.markPackageFinished(packageIds.get(index));
            refreshPanel(panel);
        } catch (SQLException ex) {
            dbError(panel, ex);
        }
    }

    // ---------- returns ----------

    public static void wireReturns(JPanel panel, JTable table, JButton btnClose, JButton btnFinished) {
        Runnable refresh = () -> {
            try {
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.Allocation a : LabDao.pendingAllocations(null)) {
                    model.addRow(new Object[]{a.sessionCode(), a.productName(),
                            fmt(a.loose() ? a.allocatedQuantity() : a.quantityBefore())
                                    + " " + a.unit(),
                            tr(a.loose() ? "ret.expectedReturned" : "ret.expectedRemaining"),
                            tr("ret.pending")});
                    ids(table).add(a.id());
                }
            } catch (SQLException e) {
                dbError(panel, e);
            }
        };
        refreshOnShow(panel, refresh);
    }

    public static void returnsClose(JPanel panel, JTable table) {
        CloseSessionDialog dialog = new CloseSessionDialog(frameOf(panel));
        Integer allocationId = selectedId(table);
        if (allocationId != null) {
            try {
                for (Records.Allocation a : LabDao.pendingAllocations(null)) {
                    if (a.id() == allocationId) {
                        setCloseSession(dialog, a.sessionId());
                        break;
                    }
                }
            } catch (SQLException ex) {
                dbError(panel, ex);
            }
        }
        dialog.setVisible(true);
        refreshPanel(panel);
    }

    public static void returnsMarkFinished(JPanel panel, JTable table) {
        Integer allocationId = selectedId(table);
        if (allocationId == null) {
            error(panel, tr("common.selectRow"));
            return;
        }
        try {
            boolean done = false;
            for (Records.Allocation a : LabDao.pendingAllocations(null)) {
                if (a.id() == allocationId && a.openedPackageId() != null) {
                    if (confirm(panel, tr("ret.finishedConfirm"))) {
                        LabDao.registerReturn(a, BigDecimal.ZERO, true);
                    }
                    done = true;
                    break;
                }
            }
            if (!done) {
                error(panel, tr("pkg.noOpened"));
            }
            refreshPanel(panel);
        } catch (SQLException ex) {
            dbError(panel, ex);
        }
    }

    // ---------- product dialog ----------

    public static void wireProductDialog(JDialog dialog, JTextField txtName,
                                         JComboBox<String> cmbPackaging, JTextField txtContent,
                                         JTextField txtUnit, JTextField txtSealed,
                                         JTextField txtThreshold, JTextField txtReception,
                                         JTextField txtExpiry, JButton btnSave, JButton btnCancel) {
        dialog.getRootPane().putClientProperty("fields",
                new Object[]{txtName, cmbPackaging, txtContent, txtUnit, txtSealed,
                        txtThreshold, txtReception, txtExpiry});
    }

    /** Save button of the product dialog: validate, then insert or update. */
    @SuppressWarnings("unchecked")
    public static void saveProduct(JDialog dialog) {
        Object[] fields = (Object[]) dialog.getRootPane().getClientProperty("fields");
        JTextField txtName = (JTextField) fields[0];
        JComboBox<String> cmbPackaging = (JComboBox<String>) fields[1];
        JTextField txtContent = (JTextField) fields[2];
        JTextField txtUnit = (JTextField) fields[3];
        JTextField txtSealed = (JTextField) fields[4];
        JTextField txtThreshold = (JTextField) fields[5];
        JTextField txtReception = (JTextField) fields[6];
        JTextField txtExpiry = (JTextField) fields[7];
        {
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                error(dialog, tr("common.required") + " " + tr("pdialog.name"));
                return;
            }
            // Validate one field at a time so only the first error shows.
            BigDecimal content = parseDecimal(dialog, txtContent, "pdialog.content");
            if (content == null) {
                return;
            }
            Integer sealed = parseInt(dialog, txtSealed, "pdialog.sealed");
            if (sealed == null) {
                return;
            }
            BigDecimal threshold = parseDecimal(dialog, txtThreshold, "pdialog.min");
            if (threshold == null) {
                return;
            }
            LocalDate reception = parseDate(dialog, txtReception, "pdialog.reception");
            if (reception == LocalDate.MIN) {
                return;
            }
            LocalDate expiry = parseDate(dialog, txtExpiry, "pdialog.expiry");
            if (expiry == LocalDate.MIN) {
                return;
            }
            if (content.compareTo(BigDecimal.ZERO) == 0) {
                error(dialog, tr("common.positive") + " " + tr("pdialog.content"));
                return;
            }
            if (reception != null && expiry != null && expiry.isBefore(reception)) {
                error(dialog, tr("pdialog.expiryBeforeReception"));
                return;
            }
            String unit = txtUnit.getText().trim();
            if (unit.isEmpty()) {
                error(dialog, tr("common.required") + " " + tr("pdialog.unit"));
                return;
            }
            try {
                Integer id = (Integer) dialog.getRootPane().getClientProperty("productId");
                LabDao.saveProduct(id, name, PACKAGING[Math.max(0, cmbPackaging.getSelectedIndex())],
                        content, unit, sealed, threshold, reception, expiry);
                dialog.dispose();
            } catch (SQLException ex) {
                dbError(dialog, ex);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static void loadProduct(JDialog dialog, int productId) {
        dialog.getRootPane().putClientProperty("productId", productId);
        Object[] fields = (Object[]) dialog.getRootPane().getClientProperty("fields");
        if (fields == null) {
            return;
        }
        try {
            Records.Product p = LabDao.product(productId).orElse(null);
            if (p == null) {
                return;
            }
            ((JTextField) fields[0]).setText(p.name());
            JComboBox<String> cmb = (JComboBox<String>) fields[1];
            for (int i = 0; i < PACKAGING.length; i++) {
                if (PACKAGING[i].equals(p.packagingType())) {
                    cmb.setSelectedIndex(i);
                }
            }
            ((JTextField) fields[2]).setText(fmt(p.contentPerPackage()));
            ((JTextField) fields[3]).setText(p.unit());
            ((JTextField) fields[4]).setText(String.valueOf(p.sealedPackages()));
            ((JTextField) fields[5]).setText(fmt(p.minThreshold()));
            ((JTextField) fields[6]).setText(p.receptionDate() == null ? "" : p.receptionDate().toString());
            ((JTextField) fields[7]).setText(p.expirationDate() == null ? "" : p.expirationDate().toString());
        } catch (SQLException e) {
            dbError(dialog, e);
        }
    }

    // ---------- room dialog ----------

    public static void wireRoomDialog(JDialog dialog, JTextField txtName,
                                      JComboBox<String> cmbLaboratory, JTextField txtCapacity,
                                      JTextField txtDesks, JTextField txtEquipment,
                                      JButton btnSave, JButton btnCancel) {
        I18n.unbindCombo(cmbLaboratory);
        List<Records.Laboratory> labs = new ArrayList<>();
        try {
            labs.addAll(LabDao.laboratories());
        } catch (SQLException e) {
            dbError(dialog, e);
        }
        cmbLaboratory.removeAllItems();
        for (Records.Laboratory lab : labs) {
            cmbLaboratory.addItem(lab.name());
        }
        dialog.getRootPane().putClientProperty("fields",
                new Object[]{txtName, cmbLaboratory, txtCapacity, txtDesks, txtEquipment, labs});
    }

    /** Save button of the room dialog: validate, then insert or update. */
    @SuppressWarnings("unchecked")
    public static void saveRoom(JDialog dialog) {
        Object[] fields = (Object[]) dialog.getRootPane().getClientProperty("fields");
        JTextField txtName = (JTextField) fields[0];
        JComboBox<String> cmbLaboratory = (JComboBox<String>) fields[1];
        JTextField txtCapacity = (JTextField) fields[2];
        JTextField txtDesks = (JTextField) fields[3];
        JTextField txtEquipment = (JTextField) fields[4];
        List<Records.Laboratory> labs = (List<Records.Laboratory>) fields[5];
        String name = txtName.getText().trim();
        if (name.isEmpty()) {
            error(dialog, tr("common.required") + " " + tr("rdialog.name"));
            return;
        }
        Integer capacity = parseInt(dialog, txtCapacity, "rdialog.capacity");
        if (capacity == null) {
            return;
        }
        Integer desks = parseInt(dialog, txtDesks, "rdialog.desks");
        if (desks == null || labs.isEmpty()) {
            return;
        }
        if (capacity == 0) {
            error(dialog, tr("common.positive") + " " + tr("rdialog.capacity"));
            return;
        }
        if (desks == 0) {
            error(dialog, tr("common.positive") + " " + tr("rdialog.desks"));
            return;
        }
        int labId = labs.get(Math.max(0, cmbLaboratory.getSelectedIndex())).id();
        try {
            Integer id = (Integer) dialog.getRootPane().getClientProperty("roomId");
            LabDao.saveRoom(id, labId, name, capacity, desks, txtEquipment.getText().trim());
            dialog.dispose();
        } catch (SQLException ex) {
            dbError(dialog, ex);
        }
    }

    @SuppressWarnings("unchecked")
    public static void loadRoom(JDialog dialog, int roomId) {
        dialog.getRootPane().putClientProperty("roomId", roomId);
        Object[] fields = (Object[]) dialog.getRootPane().getClientProperty("fields");
        if (fields == null) {
            return;
        }
        try {
            for (Records.Room r : LabDao.rooms(true)) {
                if (r.id() != roomId) {
                    continue;
                }
                ((JTextField) fields[0]).setText(r.name());
                List<Records.Laboratory> labs = (List<Records.Laboratory>) fields[5];
                for (int i = 0; i < labs.size(); i++) {
                    if (labs.get(i).id() == r.laboratoryId()) {
                        ((JComboBox<String>) fields[1]).setSelectedIndex(i);
                    }
                }
                ((JTextField) fields[2]).setText(String.valueOf(r.capacity()));
                ((JTextField) fields[3]).setText(String.valueOf(r.desks()));
                ((JTextField) fields[4]).setText(r.equipment() == null ? "" : r.equipment());
            }
        } catch (SQLException e) {
            dbError(dialog, e);
        }
    }

    // ---------- session dialog ----------

    public static void wireSessionDialog(JDialog dialog, JTextField txtDate, JTextField txtTeacher,
                                         JTextField txtGroup, JComboBox<String> cmbRoom,
                                         JButton btnSave, JButton btnCancel) {
        I18n.unbindCombo(cmbRoom);
        List<Records.Room> rooms = new ArrayList<>();
        try {
            rooms.addAll(LabDao.rooms(false));
        } catch (SQLException e) {
            dbError(dialog, e);
        }
        cmbRoom.removeAllItems();
        for (Records.Room room : rooms) {
            cmbRoom.addItem(room.name());
        }
        if (txtDate.getText().isBlank()) {
            txtDate.setText(LocalDateTime.now().format(DATE_TIME));
        }
        dialog.getRootPane().putClientProperty("fields",
                new Object[]{txtDate, txtTeacher, txtGroup, cmbRoom, rooms});
    }

    /** Create button of the session dialog: validate, then create the TP session. */
    @SuppressWarnings("unchecked")
    public static void saveSession(JDialog dialog) {
        Object[] fields = (Object[]) dialog.getRootPane().getClientProperty("fields");
        JTextField txtDate = (JTextField) fields[0];
        JTextField txtTeacher = (JTextField) fields[1];
        JTextField txtGroup = (JTextField) fields[2];
        JComboBox<String> cmbRoom = (JComboBox<String>) fields[3];
        List<Records.Room> rooms = (List<Records.Room>) fields[4];
        {
            String teacher = txtTeacher.getText().trim();
            String group = txtGroup.getText().trim();
            if (teacher.isEmpty() || group.isEmpty()) {
                error(dialog, tr("common.requiredAll"));
                return;
            }
            LocalDateTime dateTime;
            try {
                dateTime = LocalDateTime.parse(txtDate.getText().trim(), DATE_TIME);
            } catch (DateTimeParseException ex) {
                error(dialog, tr("common.invalidDateTime"));
                return;
            }
            if (rooms.isEmpty()) {
                error(dialog, tr("sdialog.noRoom"));
                return;
            }
            try {
                Integer userId = Session.currentUser() == null ? null : Session.currentUser().id();
                String code = LabDao.createSession(dateTime, teacher, group,
                        rooms.get(Math.max(0, cmbRoom.getSelectedIndex())).id(), userId);
                info(dialog, tr("sdialog.created") + " " + code);
                dialog.dispose();
            } catch (SQLException ex) {
                dbError(dialog, ex);
            }
        }
    }

    // ---------- allocate dialog ----------

    public static void wireAllocateDialog(JDialog dialog, JComboBox<String> cmbProduct,
                                          JLabel lblPackageInfo, JRadioButton rbOpened,
                                          JRadioButton rbNew, JTextField txtQty,
                                          JButton btnSave, JButton btnCancel) {
        I18n.unbindCombo(cmbProduct);
        List<Records.Product> products = new ArrayList<>();
        try {
            for (Records.Product p : LabDao.products(false)) {
                if (p.totalStock().compareTo(BigDecimal.ZERO) > 0) {
                    products.add(p);
                }
            }
        } catch (SQLException e) {
            dbError(dialog, e);
        }
        cmbProduct.removeAllItems();
        for (Records.Product p : products) {
            cmbProduct.addItem(p.name());
        }
        dialog.getRootPane().putClientProperty("allocProducts", products);
        dialog.getRootPane().putClientProperty("allocCombo", cmbProduct);
        Runnable updateInfo = () -> {
            int index = cmbProduct.getSelectedIndex();
            if (index < 0 || index >= products.size()) {
                return;
            }
            Records.Product p = products.get(index);
            StringBuilder opened = new StringBuilder();
            for (BigDecimal remaining : p.openedRemaining()) {
                if (!opened.isEmpty()) {
                    opened.append(" / ");
                }
                opened.append(fmt(remaining)).append(' ').append(p.unit());
            }
            lblPackageInfo.setText("<html>" + tr("adialog.sealed") + ": <b>" + p.sealedPackages()
                    + "</b> &nbsp;•&nbsp; " + tr("adialog.content") + ": "
                    + fmt(p.contentPerPackage()) + " " + p.unit() + "<br>"
                    + tr("adialog.opened") + ": " + (opened.isEmpty() ? "—" : opened) + "</html>");
            rbOpened.setEnabled(!p.openedRemaining().isEmpty() && !p.isLoose());
            rbNew.setEnabled(p.sealedPackages() > 0 && !p.isLoose());
            if (!p.openedRemaining().isEmpty() && !p.isLoose()) {
                rbOpened.setText(tr("adialog.fromOpenedBase") + " ("
                        + fmt(p.openedRemaining().get(0)) + " " + p.unit() + ")");
            } else {
                rbOpened.setText(tr("adialog.fromOpenedBase"));
            }
            rbNew.setText(tr("adialog.openNewBase") + " ("
                    + fmt(p.contentPerPackage()) + " " + p.unit() + ")");
            if (rbOpened.isEnabled()) {
                rbOpened.setSelected(true);
            } else if (rbNew.isEnabled()) {
                rbNew.setSelected(true);
            }
        };
        dialog.getRootPane().putClientProperty("allocUpdateInfo", updateInfo);
        dialog.getRootPane().putClientProperty("allocFields",
                new Object[]{cmbProduct, rbNew, txtQty});
        updateInfo.run();
    }

    /** Product combo of the allocate dialog: refresh the package information. */
    public static void allocateProductChanged(JDialog dialog) {
        Object updateInfo = dialog.getRootPane().getClientProperty("allocUpdateInfo");
        if (updateInfo instanceof Runnable runnable) {
            runnable.run();
        }
    }

    /** Confirm button of the allocate dialog: validate, then allocate. */
    @SuppressWarnings("unchecked")
    public static void saveAllocate(JDialog dialog) {
        Object[] allocFields = (Object[]) dialog.getRootPane().getClientProperty("allocFields");
        JComboBox<String> cmbProduct = (JComboBox<String>) allocFields[0];
        JRadioButton rbNew = (JRadioButton) allocFields[1];
        JTextField txtQty = (JTextField) allocFields[2];
        List<Records.Product> products =
                (List<Records.Product>) dialog.getRootPane().getClientProperty("allocProducts");
        {
            int index = cmbProduct.getSelectedIndex();
            if (index < 0 || index >= products.size()) {
                error(dialog, tr("adialog.noProduct"));
                return;
            }
            Records.Product product = products.get(index);
            if (product.isExpired()) {
                error(dialog, tr("adialog.expired"));
                return;
            }
            BigDecimal quantity = parseDecimal(dialog, txtQty, "adialog.qty");
            if (quantity == null || quantity.compareTo(BigDecimal.ZERO) == 0) {
                if (quantity != null) {
                    error(dialog, tr("common.positive"));
                }
                return;
            }
            boolean openNew = rbNew.isSelected() && !product.isLoose();
            BigDecimal available = product.isLoose()
                    ? BigDecimal.valueOf(product.sealedPackages())
                    : openNew ? product.contentPerPackage()
                    : product.openedRemaining().isEmpty() ? BigDecimal.ZERO
                    : product.openedRemaining().get(0);
            if (quantity.compareTo(available) > 0) {
                error(dialog, tr("adialog.tooMuch") + " " + fmt(available) + " " + product.unit());
                return;
            }
            try {
                Integer sessionId = (Integer) dialog.getRootPane().getClientProperty("sessionId");
                if (sessionId == null) {
                    var open = LabDao.latestOpenSession();
                    if (open.isEmpty()) {
                        error(dialog, tr("adialog.noOpenSession"));
                        return;
                    }
                    sessionId = open.get().id();
                }
                LabDao.allocate(sessionId, product, openNew, quantity);
                info(dialog, tr("adialog.done"));
                dialog.dispose();
            } catch (SQLException ex) {
                dbError(dialog, ex);
            }
        }
    }

    public static void setAllocateSession(JDialog dialog, int sessionId) {
        dialog.getRootPane().putClientProperty("sessionId", sessionId);
    }

    @SuppressWarnings("unchecked")
    public static void setAllocateProduct(JDialog dialog, int productId) {
        List<Records.Product> products =
                (List<Records.Product>) dialog.getRootPane().getClientProperty("allocProducts");
        JComboBox<String> combo =
                (JComboBox<String>) dialog.getRootPane().getClientProperty("allocCombo");
        if (products == null || combo == null) {
            return;
        }
        for (int i = 0; i < products.size(); i++) {
            if (products.get(i).id() == productId) {
                combo.setSelectedIndex(i);
            }
        }
    }

    // ---------- close session dialog ----------

    public static void wireCloseDialog(JDialog dialog, JTable table, JCheckBox chkFinished,
                                       JButton btnSave, JButton btnCancel) {
        List<Records.Allocation> allocations = new ArrayList<>();
        dialog.getRootPane().putClientProperty("closeAllocations", allocations);
        dialog.getRootPane().putClientProperty("closeTable", table);
        Runnable load = () -> {
            try {
                Integer sessionId = (Integer) dialog.getRootPane().getClientProperty("sessionId");
                if (sessionId == null) {
                    var open = LabDao.latestOpenSession();
                    sessionId = open.map(Records.LabSession::id).orElse(null);
                }
                allocations.clear();
                if (sessionId != null) {
                    allocations.addAll(LabDao.pendingAllocations(sessionId));
                }
                DefaultTableModel model = model(table);
                model.setRowCount(0);
                ids(table).clear();
                for (Records.Allocation a : allocations) {
                    model.addRow(new Object[]{a.productName(),
                            fmt(a.loose() ? a.allocatedQuantity() : a.quantityBefore())
                                    + " " + a.unit(), "", tr("common.no")});
                    ids(table).add(a.id());
                }
                if (allocations.isEmpty()) {
                    info(dialog, tr("cdialog.nothingPending"));
                }
            } catch (SQLException e) {
                dbError(dialog, e);
            }
        };
        dialog.getRootPane().putClientProperty("closeLoad", load);
        dialog.getRootPane().putClientProperty("closeFields",
                new Object[]{table, chkFinished});
        load.run();
    }

    /** Finished checkbox of the close dialog: mirror it in the table row. */
    public static void closeFinishedToggled(JDialog dialog, JTable table,
                                            JCheckBox chkFinished) {
        int row = table.getSelectedRow();
        if (row >= 0) {
            model(table).setValueAt(chkFinished.isSelected()
                    ? tr("common.yes") : tr("common.no"), row, 3);
        }
    }

    /** Confirm button of the close dialog: validate returns, update stock. */
    @SuppressWarnings("unchecked")
    public static void saveClose(JDialog dialog) {
        Object[] closeFields = (Object[]) dialog.getRootPane().getClientProperty("closeFields");
        JTable table = (JTable) closeFields[0];
        JCheckBox chkFinished = (JCheckBox) closeFields[1];
        List<Records.Allocation> allocations = (List<Records.Allocation>)
                dialog.getRootPane().getClientProperty("closeAllocations");
        {
            if (table.isEditing()) {
                table.getCellEditor().stopCellEditing();
            }
            DefaultTableModel model = model(table);
            try {
                for (int i = 0; i < allocations.size(); i++) {
                    Records.Allocation a = allocations.get(i);
                    Object cell = model.getValueAt(i, 2);
                    String text = cell == null ? "" : cell.toString().trim().replace(',', '.');
                    if (text.isEmpty()) {
                        error(dialog, tr("cdialog.fillAll") + " " + a.productName());
                        return;
                    }
                    BigDecimal value;
                    try {
                        value = new BigDecimal(text);
                    } catch (NumberFormatException ex) {
                        error(dialog, tr("common.invalidNumber") + " " + a.productName());
                        return;
                    }
                    BigDecimal max = a.loose() ? a.allocatedQuantity() : a.quantityBefore();
                    if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(max) > 0) {
                        error(dialog, tr("cdialog.tooMuch") + " " + a.productName()
                                + " (" + fmt(max) + " " + a.unit() + ")");
                        return;
                    }
                }
                for (int i = 0; i < allocations.size(); i++) {
                    Records.Allocation a = allocations.get(i);
                    BigDecimal value = new BigDecimal(
                            model.getValueAt(i, 2).toString().trim().replace(',', '.'));
                    boolean finished = chkFinished.isSelected()
                            && table.getSelectedRow() == i;
                    LabDao.registerReturn(a, value, finished);
                }
                info(dialog, tr("cdialog.done"));
                dialog.dispose();
            } catch (SQLException ex) {
                dbError(dialog, ex);
            }
        }
    }

    public static void setCloseSession(JDialog dialog, int sessionId) {
        dialog.getRootPane().putClientProperty("sessionId", sessionId);
        Runnable load = (Runnable) dialog.getRootPane().getClientProperty("closeLoad");
        if (load != null) {
            load.run();
        }
    }
}
