package com.mycompany.labconsumables.util;

import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.WeakHashMap;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Bilingual (Arabic / English) UI texts.
 * Components register a message key once; switching the locale
 * re-applies every registered text and flips text alignment.
 */
public final class I18n {

    private static Locale locale = Locale.forLanguageTag("ar");
    private static ResourceBundle bundle = load(locale);

    private static final Map<JComponent, String> TEXT_BINDINGS = new WeakHashMap<>();
    private static final Map<JTable, String[]> TABLE_BINDINGS = new WeakHashMap<>();
    private static final Map<JComboBox<?>, String[]> COMBO_BINDINGS = new WeakHashMap<>();
    private static final Map<Window, String> TITLE_BINDINGS = new WeakHashMap<>();
    private static final List<Runnable> LISTENERS = new ArrayList<>();

    private I18n() {
    }

    private static ResourceBundle load(Locale loc) {
        return ResourceBundle.getBundle("i18n.messages", loc);
    }

    public static Locale locale() {
        return locale;
    }

    public static boolean isArabic() {
        return "ar".equals(locale.getLanguage());
    }

    public static String tr(String key) {
        try {
            return bundle.getString(key);
        } catch (MissingResourceException ex) {
            return key;
        }
    }

    public static void setLocale(Locale newLocale) {
        locale = newLocale;
        bundle = load(newLocale);
        applyAll();
        for (Runnable listener : new ArrayList<>(LISTENERS)) {
            listener.run();
        }
    }

    public static void addListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static void bindText(JComponent component, String key) {
        TEXT_BINDINGS.put(component, key);
    }

    public static void bindTable(JTable table, String... columnKeys) {
        TABLE_BINDINGS.put(table, columnKeys);
    }

    @SuppressWarnings("unchecked")
    public static void bindCombo(JComboBox<String> combo, String... itemKeys) {
        COMBO_BINDINGS.put(combo, itemKeys);
    }

    /** Stops managing a combo whose items come from the database. */
    public static void unbindCombo(JComboBox<?> combo) {
        COMBO_BINDINGS.remove(combo);
    }

    public static void bindTitle(Window window, String key) {
        TITLE_BINDINGS.put(window, key);
    }

    public static void applyAll() {
        int align = isArabic() ? SwingConstants.RIGHT : SwingConstants.LEFT;
        for (Map.Entry<JComponent, String> e : TEXT_BINDINGS.entrySet()) {
            JComponent c = e.getKey();
            String text = tr(e.getValue());
            if (c instanceof JLabel label) {
                label.setText(text);
                if (label.getHorizontalAlignment() != SwingConstants.CENTER) {
                    label.setHorizontalAlignment(align);
                    label.setAlignmentX(isArabic() ? 1.0f : 0.0f);
                }
            } else if (c instanceof AbstractButton button) {
                button.setText(text);
                if (button.getHorizontalAlignment() != SwingConstants.CENTER) {
                    button.setHorizontalAlignment(align);
                    button.setAlignmentX(isArabic() ? 1.0f : 0.0f);
                }
            }
        }
        for (Map.Entry<JTable, String[]> e : TABLE_BINDINGS.entrySet()) {
            JTable table = e.getKey();
            String[] keys = e.getValue();
            if (table.getModel() instanceof DefaultTableModel model) {
                Object[] titles = new Object[keys.length];
                for (int i = 0; i < keys.length; i++) {
                    titles[i] = tr(keys[i]);
                }
                model.setColumnIdentifiers(titles);
            }
            table.setComponentOrientation(isArabic()
                    ? java.awt.ComponentOrientation.RIGHT_TO_LEFT
                    : java.awt.ComponentOrientation.LEFT_TO_RIGHT);
        }
        for (Map.Entry<JComboBox<?>, String[]> e : COMBO_BINDINGS.entrySet()) {
            @SuppressWarnings("unchecked")
            JComboBox<String> combo = (JComboBox<String>) e.getKey();
            int selected = Math.max(0, combo.getSelectedIndex());
            combo.removeAllItems();
            for (String key : e.getValue()) {
                combo.addItem(tr(key));
            }
            if (combo.getItemCount() > 0) {
                combo.setSelectedIndex(Math.min(selected, combo.getItemCount() - 1));
            }
        }
        for (Map.Entry<Window, String> e : TITLE_BINDINGS.entrySet()) {
            if (e.getKey() instanceof JFrame frame) {
                frame.setTitle(tr(e.getValue()));
            } else if (e.getKey() instanceof javax.swing.JDialog dialog) {
                dialog.setTitle(tr(e.getValue()));
            }
        }
        for (Window window : Window.getWindows()) {
            alignTextFields(window, align);
        }
    }

    private static void alignTextFields(Container container, int align) {
        for (Component child : container.getComponents()) {
            if (child instanceof JTextField field) {
                field.setHorizontalAlignment(align);
            }
            if (child instanceof JComponent jc) {
                jc.setAlignmentX(isArabic() ? 1.0f : 0.0f);
            }
            if (child instanceof Container nested) {
                alignTextFields(nested, align);
            }
        }
    }
}
