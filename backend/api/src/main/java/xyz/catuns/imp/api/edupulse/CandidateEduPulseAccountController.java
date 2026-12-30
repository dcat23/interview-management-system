package xyz.catuns.imp.api.edupulse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/candidates/{id}/edupulse-account")
@RequiredArgsConstructor
@Tag(name = "Candidates")
@SecurityRequirement(name = "bearerAuth")
class CandidateEduPulseAccountController {

    private final CandidateEduPulseAccountService accounts;

    /** @param accountId the account's Auth0 user ID, which EduPulse shows the candidate; null when not linked */
    record EduPulseAccount(
            @NotBlank @Size(max = 255) @Pattern(regexp = "[^|\\s]+\\|\\S+", message = "must look like github|12345")
            String accountId) {
    }

    @GetMapping
    @Operation(summary = "The candidate's linked EduPulse account", description = "Admin and marketer.")
    EduPulseAccount get(@PathVariable UUID id) {
        return new EduPulseAccount(accounts.get(id));
    }

    @PutMapping
    @Operation(summary = "Link the candidate's EduPulse account", description = "Replaces an earlier link. Admin and marketer.")
    EduPulseAccount link(@PathVariable UUID id, @Valid @RequestBody EduPulseAccount request) {
        return new EduPulseAccount(accounts.link(id, request.accountId()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Unlink the candidate's EduPulse account", description = "Admin and marketer.")
    void unlink(@PathVariable UUID id) {
        accounts.unlink(id);
    }
}
