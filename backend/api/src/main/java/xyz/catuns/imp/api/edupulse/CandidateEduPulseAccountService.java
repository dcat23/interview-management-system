package xyz.catuns.imp.api.edupulse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.BadRequestException;
import xyz.catuns.spring.base.exception.controller.ConflictException;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.UUID;

/**
 * Links a candidate to their EduPulse account. Staff make each link, from the account ID the candidate gives them:
 * accounts are never matched by email or name.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
@PreAuthorize("hasAnyRole('ADMIN','MARKETER')")
public class CandidateEduPulseAccountService {

    private final UserRepository users;
    private final EduPulseProperties properties;

    @Transactional(readOnly = true)
    public String get(UUID candidateId) {
        return candidate(candidateId).getIdpSubject();
    }

    public String link(UUID candidateId, String accountId) {
        if (!properties.enabled()) {
            throw new BadRequestException("EduPulse sign-in is not set up in IMS");
        }
        User candidate = candidate(candidateId);
        users.findByIdpIssuerAndIdpSubject(properties.issuer(), accountId)
                .filter(other -> !other.getId().equals(candidateId))
                .ifPresent(other -> {
                    throw new ConflictException("This EduPulse account is linked to another candidate");
                });
        candidate.setIdpIssuer(properties.issuer());
        candidate.setIdpSubject(accountId);
        log.info("Linked an EduPulse account to candidate {}", candidateId);
        return accountId;
    }

    public void unlink(UUID candidateId) {
        User candidate = candidate(candidateId);
        candidate.setIdpIssuer(null);
        candidate.setIdpSubject(null);
        log.info("Unlinked the EduPulse account of candidate {}", candidateId);
    }

    private User candidate(UUID id) {
        return users.findById(id)
                .filter(user -> user.hasRole(UserRole.CANDIDATE))
                .orElseThrow(() -> new NotFoundException("Candidate not found"));
    }
}
