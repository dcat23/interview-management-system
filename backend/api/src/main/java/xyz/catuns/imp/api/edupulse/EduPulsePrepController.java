package xyz.catuns.imp.api.edupulse;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** For EduPulse, with the candidate's own EduPulse token (see {@link EduPulseSecurityConfig}). */
@RestController
@RequiredArgsConstructor
class EduPulsePrepController {

    private final EduPulsePrepService prepService;

    /**
     * Question IDs in the order to prepare them, and nothing more: EduPulse must not learn about clients, rounds,
     * sessions or notes. It reads the questions from the question bank itself.
     */
    record EduPulsePrepResponse(List<UUID> questionIds) {
    }

    @GetMapping("/edupulse/prep")
    EduPulsePrepResponse prep(@AuthenticationPrincipal Jwt token) {
        return new EduPulsePrepResponse(prepService.prep(token.getClaimAsString("iss"), token.getSubject()));
    }
}
