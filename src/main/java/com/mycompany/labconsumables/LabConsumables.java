package com.mycompany.labconsumables;

import com.mycompany.labconsumables.db.DatabaseInitializer;
import com.mycompany.labconsumables.util.AppDialog;
import com.mycompany.labconsumables.util.AppTheme;
import com.mycompany.labconsumables.util.I18n;
import com.mycompany.labconsumables.view.LoginFrame;
import java.sql.SQLException;

/**
 * Lab Consumables Management System - entry point.
 *
 * <p>On startup the program checks the MySQL database (XAMPP): on the
 * first run it creates the database, the tables and the starter accounts;
 * on later runs it reuses them without touching the stored data.</p>
 */
public class LabConsumables {

    public static void main(String[] args) {
        AppTheme.setup();
        try {
            DatabaseInitializer.initialize();
        } catch (SQLException e) {
            boolean arabic = I18n.isArabic();
            AppDialog.error(null, arabic
                    ? "تعذّر الاتصال بقاعدة البيانات.\nشغّل MySQL من XAMPP أولًا ثم أعد فتح البرنامج."
                    : "Could not connect to the database.\nStart MySQL from XAMPP first, then reopen the program.");
            return;
        }
        java.awt.EventQueue.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
