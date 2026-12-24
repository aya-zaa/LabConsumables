package com.mycompany.labconsumables.util;

import com.mycompany.labconsumables.model.User;

/** The currently signed-in user, set at login and cleared at logout. */
public final class Session {

    private static User currentUser;

    private Session() {
    }

    public static void setCurrentUser(User user) {
        currentUser = user;
    }

    public static User currentUser() {
        return currentUser;
    }

    public static void clear() {
        currentUser = null;
    }
}
