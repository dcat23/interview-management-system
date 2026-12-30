package xyz.catuns.imp.api.user.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Type;
import org.hibernate.annotations.UpdateTimestamp;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * An IMS user. Maps the same {@code users} table the jwt 1.x {@code UserEntity} superclass did;
 * jwt 2.x has no user model, so the columns it brought are declared here.
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String password;

    @Column(name = "name", nullable = false)
    private String name;

    /** At least one. CANDIDATE is never combined with another role (see UserRoles). */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Type(UserRoleType.class)
    @Column(name = "role", nullable = false)
    private Set<UserRole> roles = EnumSet.noneOf(UserRole.class);

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** A candidate's EduPulse account, linked by staff. Never used to sign in to IMS. */
    @Column(name = "idp_issuer")
    private String idpIssuer;

    @Column(name = "idp_subject")
    private String idpSubject;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().sorted().map(r -> new SimpleGrantedAuthority(r.authority())).toList();
    }

    public boolean hasRole(UserRole role) {
        return roles.contains(role);
    }

    /** Replaces the roles; copied so the entity never holds the caller's set. */
    public void setRoles(Collection<UserRole> roles) {
        this.roles = roles.isEmpty() ? EnumSet.noneOf(UserRole.class) : EnumSet.copyOf(roles);
    }

    /** The login name, and the token subject: IMS code reads the authentication name as the email. */
    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }
}
