package xyz.catuns.imp.api.user.entity;

public enum UserRole {
    CANDIDATE,
    MARKETER,
    SUPPORTER,
    ADMIN,
    /** Approves question proposals. Usually held with another role; admins grant it. */
    REVIEWER;

    /** The Spring Security authority for this role. */
    public String authority() {
        return "ROLE_" + name();
    }
}
