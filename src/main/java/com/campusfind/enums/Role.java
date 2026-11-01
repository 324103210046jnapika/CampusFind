package com.campusfind.enums;

/**
 * User roles within CampusFind governing role-based access control (RBAC).
 */
public enum Role {
    STUDENT("Student"),
    ADMIN("Administrator");

    private final String displayName;

    Role(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getAuthority() {
        return "ROLE_" + this.name();
    }
}
