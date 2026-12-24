package com.mycompany.labconsumables.util;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Message dialogs in the application's own Scientific Teal design,
 * instead of the plain default JOptionPane look. Used for success,
 * error and confirmation messages everywhere in the program.
 */
public final class AppDialog {

    public enum Kind { SUCCESS, ERROR, CONFIRM, CHOICE }

    private AppDialog() {
    }

    public static void info(Component parent, String message) {
        show(parent, Kind.SUCCESS, I18n.tr("common.info"), message, null);
    }

    public static void error(Component parent, String message) {
        show(parent, Kind.ERROR, I18n.tr("common.error"), message, null);
    }

    public static boolean confirm(Component parent, String message) {
        return show(parent, Kind.CONFIRM, I18n.tr("common.confirm"), message, null) == 0;
    }

    /** Returns the chosen option text, or null when cancelled. */
    public static String choose(Component parent, String title, String message, String[] options) {
        JComboBox<String> combo = new JComboBox<>(options);
        combo.setFont(new Font("Cairo", Font.PLAIN, 14));
        combo.setBackground(Color.WHITE);
        combo.setMaximumSize(new Dimension(360, 44));
        combo.setPreferredSize(new Dimension(360, 44));
        int result = show(parent, Kind.CHOICE, title, message, combo);
        return result == 0 ? (String) combo.getSelectedItem() : null;
    }

    /** Shows the dialog and returns 0 for the primary button, 1 otherwise. */
    private static int show(Component parent, Kind kind, String title,
                            String message, JComboBox<String> combo) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, title, JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setResizable(false);
        boolean arabic = I18n.isArabic();

        // Deep Teal header with the logo and the title, like the other dialogs.
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(AppTheme.DEEP_TEAL);
        header.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));
        JLabel lblTitle = new JLabel(title);
        lblTitle.setFont(new Font("Cairo", Font.BOLD, 17));
        lblTitle.setForeground(Color.WHITE);
        lblTitle.setHorizontalAlignment(arabic ? JLabel.RIGHT : JLabel.LEFT);
        header.add(lblTitle, BorderLayout.CENTER);
        java.net.URL logoUrl = AppDialog.class.getResource("/images/logo-48.png");
        if (logoUrl != null) {
            JLabel logo = new JLabel(new ImageIcon(logoUrl));
            header.add(logo, arabic ? BorderLayout.WEST : BorderLayout.EAST);
        }

        // Body: status icon, message text and, for choices, the combo box.
        JPanel body = new JPanel();
        body.setBackground(Color.WHITE);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(22, 24, 8, 24));
        JPanel messageRow = new JPanel(new BorderLayout(16, 0));
        messageRow.setBackground(Color.WHITE);
        messageRow.add(new StatusIcon(kind), arabic ? BorderLayout.EAST : BorderLayout.WEST);
        JLabel lblMessage = new JLabel("<html><div style='width:340px;text-align:"
                + (arabic ? "right" : "left") + "'>"
                + message.replace("\n", "<br>") + "</div></html>");
        lblMessage.setFont(new Font("Cairo", Font.PLAIN, 15));
        lblMessage.setForeground(new Color(0x1E, 0x2A, 0x2E));
        lblMessage.setHorizontalAlignment(arabic ? JLabel.RIGHT : JLabel.LEFT);
        messageRow.add(lblMessage, BorderLayout.CENTER);
        messageRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        body.add(messageRow);
        if (combo != null) {
            body.add(Box.createVerticalStrut(16));
            combo.setAlignmentX(Component.CENTER_ALIGNMENT);
            body.add(combo);
        }

        // Buttons: turquoise primary, white secondary with a mint border.
        int[] result = {1};
        JPanel buttons = new JPanel(new FlowLayout(
                arabic ? FlowLayout.LEFT : FlowLayout.RIGHT, 12, 0));
        buttons.setBackground(Color.WHITE);
        buttons.setBorder(BorderFactory.createEmptyBorder(16, 24, 20, 24));
        String primaryText = switch (kind) {
            case CONFIRM -> I18n.tr("common.yes");
            case CHOICE -> I18n.tr("common.confirm");
            default -> I18n.tr("common.ok");
        };
        JButton primary = button(primaryText, true);
        primary.addActionListener(e -> {
            result[0] = 0;
            dialog.dispose();
        });
        buttons.add(primary);
        if (kind == Kind.CONFIRM || kind == Kind.CHOICE) {
            JButton secondary = button(
                    kind == Kind.CONFIRM ? I18n.tr("common.no") : I18n.tr("common.cancel"), false);
            secondary.addActionListener(e -> dialog.dispose());
            buttons.add(secondary);
        }
        dialog.getRootPane().setDefaultButton(primary);

        dialog.getContentPane().setBackground(Color.WHITE);
        dialog.add(header, BorderLayout.NORTH);
        dialog.add(body, BorderLayout.CENTER);
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(460, dialog.getHeight()));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        return result[0];
    }

    private static JButton button(String text, boolean primary) {
        JButton button = new JButton(text);
        button.setFont(new Font("Cairo", Font.BOLD, 14));
        button.setPreferredSize(new Dimension(130, 42));
        button.setFocusPainted(false);
        button.putClientProperty("JButton.buttonType", "roundRect");
        if (primary) {
            button.setBackground(AppTheme.TURQUOISE);
            button.setForeground(Color.WHITE);
            button.setBorder(BorderFactory.createEmptyBorder());
        } else {
            button.setBackground(Color.WHITE);
            button.setForeground(AppTheme.DEEP_TEAL);
            button.setBorder(BorderFactory.createLineBorder(AppTheme.SOFT_MINT, 2));
        }
        return button;
    }

    /** Colored circle with a check, exclamation or question mark. */
    private static final class StatusIcon extends JPanel {
        private final Kind kind;

        StatusIcon(Kind kind) {
            this.kind = kind;
            setBackground(Color.WHITE);
            setPreferredSize(new Dimension(52, 52));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            Color circle = switch (kind) {
                case SUCCESS -> AppTheme.TURQUOISE;
                case ERROR -> new Color(0xC0, 0x39, 0x2B);
                case CONFIRM, CHOICE -> AppTheme.DEEP_TEAL;
            };
            g2.setColor(circle);
            g2.fillOval(2, 2, 48, 48);
            g2.setColor(Color.WHITE);
            if (kind == Kind.SUCCESS) {
                // Drawn by hand: the Cairo font has no check-mark glyph.
                g2.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g2.drawPolyline(new int[]{15, 23, 38}, new int[]{27, 35, 18}, 3);
            } else {
                g2.setFont(new Font("Cairo", Font.BOLD, 28));
                String symbol = kind == Kind.ERROR ? "!" : "؟";
                int width = g2.getFontMetrics().stringWidth(symbol);
                g2.drawString(symbol, (52 - width) / 2, 38);
            }
            g2.dispose();
        }
    }
}
