package com.mycompany.labconsumables.model;

/**
 * A user account stored in the database. The role comes from the account,
 * never from a choice made on the login screen.
 */
public record User(int id, String username, String fullName, Role role) {

    public enum Role {
        ENGINEER, TECHNICIAN
    }

    public boolean isEngineer() {
        return role == Role.ENGINEER;
    }
}
