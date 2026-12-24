package com.mycompany.labconsumables.util;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.io.InputStream;
import javax.swing.JTable;
import javax.swing.UIManager;

/**
 * Scientific Teal theme: FlatLaf look and feel, Cairo font, palette colors.
 */
public final class AppTheme {

    public static final Color DEEP_TEAL = new Color(0x06, 0x3B, 0x46);
    public static final Color TEAL_MID = new Color(0x08, 0x7E, 0x8B);
    public static final Color TURQUOISE = new Color(0x42, 0xB7, 0xAE);
    public static final Color SOFT_MINT = new Color(0xB8, 0xE3, 0xD5);
    public static final Color CANVAS = new Color(0xF3, 0xF8, 0xF6);

    private AppTheme() {
    }

    public static void setup() {
        registerFont("/fonts/Cairo-Regular.ttf");
        registerFont("/fonts/Cairo-Bold.ttf");
        FlatLightLaf.setup();
        UIManager.put("defaultFont", new Font("Cairo", Font.PLAIN, 13));
        UIManager.put("@accentColor", TEAL_MID);
        UIManager.put("Component.arc", 8);
        UIManager.put("Button.arc", 8);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("TableHeader.background", CANVAS);
        UIManager.put("TableHeader.foreground", DEEP_TEAL);
        UIManager.put("TableHeader.font", new Font("Cairo", Font.BOLD, 12));
        UIManager.put("Table.gridColor", new Color(0xE2, 0xF1, 0xEC));
        UIManager.put("Table.selectionBackground", SOFT_MINT);
        UIManager.put("Table.selectionForeground", DEEP_TEAL);
        UIManager.put("ScrollBar.thumbArc", 999);
    }

    private static void registerFont(String resource) {
        try (InputStream in = AppTheme.class.getResourceAsStream(resource)) {
            if (in != null) {
                Font font = Font.createFont(Font.TRUETYPE_FONT, in);
                GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
            }
        } catch (Exception ex) {
            // Fall back to the system font if Cairo cannot be loaded.
        }
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(34);
        table.setShowVerticalLines(false);
        table.getTableHeader().setPreferredSize(
                new java.awt.Dimension(0, 38));
        table.getTableHeader().setReorderingAllowed(false);
    }
}
