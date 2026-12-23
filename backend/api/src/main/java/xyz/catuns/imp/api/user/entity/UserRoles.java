package xyz.catuns.imp.api.user.entity;

import xyz.catuns.spring.base.exception.controller.BadRequestException;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The rules for a user's set of roles. */
public final class UserRoles {

    private UserRoles() {
    }

    /**
     * At least one role, and CANDIDATE alone: a candidate is the subject of interview processes,
     * so a candidate account never also works on them.
     */
    public static Set<UserRole> validate(Collection<UserRole> roles) {
        if (roles == null || roles.isEmpty() || roles.contains(null)) {
            throw new BadRequestException("At least one role is required");
        }
        Set<UserRole> set = EnumSet.copyOf(roles);
        if (set.contains(UserRole.CANDIDATE) && set.size() > 1) {
            throw new BadRequestException("CANDIDATE cannot be combined with other roles");
        }
        return set;
    }

    /** Sorted in enum order, for responses. */
    public static List<UserRole> sorted(Collection<UserRole> roles) {
        return roles.stream().sorted().toList();
    }
}
