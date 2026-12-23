package xyz.catuns.imp.api.oauth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Who created each pre-registered client ({@code oauth_client_owners}). Dynamic clients have none. */
@Component
public class OAuthClientOwners {

    private final JdbcTemplate jdbc;

    OAuthClientOwners(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void add(String registeredClientId, UUID ownerId) {
        jdbc.update("INSERT INTO oauth_client_owners (registered_client_id, owner_id) VALUES (?, ?)",
                registeredClientId, ownerId);
    }

    /** The owner's email for a client, by its public {@code client_id}; empty if no one owns it. */
    Optional<String> ownerEmailByClientId(String clientId) {
        List<String> emails = jdbc.queryForList("""
                SELECT u.email
                  FROM oauth_client_owners o
                  JOIN oauth2_registered_client c ON c.id = o.registered_client_id
                  JOIN users u ON u.id = o.owner_id
                 WHERE c.client_id = ?
                """, String.class, clientId);
        return emails.stream().findFirst();
    }

    Optional<UUID> ownerId(String registeredClientId) {
        List<UUID> owners = jdbc.queryForList(
                "SELECT owner_id FROM oauth_client_owners WHERE registered_client_id = ?", UUID.class, registeredClientId);
        return owners.stream().findFirst();
    }

    /** Registered client IDs (the internal {@code id}) the user owns, newest first. */
    List<String> ownedBy(UUID ownerId) {
        return jdbc.queryForList("""
                SELECT o.registered_client_id
                  FROM oauth_client_owners o
                 WHERE o.owner_id = ?
                 ORDER BY o.created_at DESC
                """, String.class, ownerId);
    }

    /** Deletes a client with its grants and consents; its owner row goes with it (ON DELETE CASCADE). */
    void deleteClient(String registeredClientId) {
        jdbc.update("DELETE FROM oauth2_authorization WHERE registered_client_id = ?", registeredClientId);
        jdbc.update("DELETE FROM oauth2_authorization_consent WHERE registered_client_id = ?", registeredClientId);
        jdbc.update("DELETE FROM oauth2_registered_client WHERE id = ?", registeredClientId);
    }
}
