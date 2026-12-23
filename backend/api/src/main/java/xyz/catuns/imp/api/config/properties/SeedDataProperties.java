package xyz.catuns.imp.api.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import xyz.catuns.imp.api.user.entity.UserRole;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Data
@ConfigurationProperties(prefix = "app.seed")
public class SeedDataProperties {

    /**
     * Seed Data Users
     */
    private List<SeedDataUser> users = new ArrayList<>();

    public record SeedDataUser(String name, String email, Set<UserRole> roles, String password) {

        public SeedDataUser {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Seed user 'name' is required");
            if (roles == null || roles.isEmpty()) throw new IllegalArgumentException("Seed user 'roles' is required");
            if (email == null || email.isBlank()) email = name.toLowerCase().replace("\\W+", ".") + "@system.local";
            if (password == null) password = "";
        }
    }
}
