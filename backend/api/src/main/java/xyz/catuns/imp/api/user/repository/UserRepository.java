package xyz.catuns.imp.api.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    /** The candidate linked to an EduPulse account. */
    Optional<User> findByIdpIssuerAndIdpSubject(String idpIssuer, String idpSubject);

    boolean existsByEmail(String email);

    /** Users holding the role, among others. */
    @Query("select distinct u from User u join u.roles r where r = :role")
    List<User> findByRole(@Param("role") UserRole role);

    @Query("select distinct u from User u join u.roles r where r = :role and u.active = true")
    List<User> findByRoleAndActiveTrue(@Param("role") UserRole role);
}
