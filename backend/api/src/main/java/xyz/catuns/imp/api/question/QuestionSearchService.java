package xyz.catuns.imp.api.question;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import xyz.catuns.imp.api.question.dto.QuestionResponse;

import java.util.UUID;

/** Full-text search, ranked by the question bank; with a client, only questions asked in its sessions. */
@Service
@RequiredArgsConstructor
public class QuestionSearchService {

    private final BankQuestionService bank;

    @PreAuthorize("hasAnyRole('ADMIN','MARKETER','SUPPORTER','REVIEWER','AI_AGENT')")
    public Page<QuestionResponse> search(String q, UUID clientId, Pageable pageable) {
        return bank.list(clientId, null, q, pageable);
    }
}
