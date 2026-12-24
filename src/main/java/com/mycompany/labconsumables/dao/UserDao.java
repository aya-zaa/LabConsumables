package com.mycompany.labconsumables.dao;

import com.mycompany.labconsumables.db.Database;
import com.mycompany.labconsumables.model.User;
import com.mycompany.labconsumables.util.PasswordUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Reads user accounts and verifies login credentials. */
public final class UserDao {

    private UserDao() {
    }

    public static Optional<User> authenticate(String username, String password) throws SQLException {
        String sql = "SELECT id, username, password_hash, password_salt, full_name, role "
                + "FROM users WHERE username = ? AND active = TRUE";
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username.trim());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                String salt = result.getString("password_salt");
                String hash = result.getString("password_hash");
                if (!PasswordUtil.matches(salt, hash, password)) {
                    return Optional.empty();
                }
                return Optional.of(new User(
                        result.getInt("id"),
                        result.getString("username"),
                        result.getString("full_name"),
                        User.Role.valueOf(result.getString("role"))));
            }
        }
    }
}
