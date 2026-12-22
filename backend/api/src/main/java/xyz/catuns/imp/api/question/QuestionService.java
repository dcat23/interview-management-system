package xyz.catuns.imp.api.question;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.config.CacheConfig;
import xyz.catuns.imp.api.question.dto.CreateQuestionRequest;
import xyz.catuns.imp.api.question.dto.QuestionResponse;
import xyz.catuns.imp.api.question.dto.UpdateQuestionRequest;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.UUID;

/**
 * {@code /questions}: IMS's question shape over the question bank (see {@link BankQuestionService}).
 * IMS checks its roles here; the bank checks again with the caller's identity.
 */
@Service
@RequiredArgsConstructor
public class QuestionService {

    private final ClientRepository clientRepository;
    private final BankQuestionService bank;

    @PreAuthorize("hasAnyRole('ADMIN','MARKETER','SUPPORTER','REVIEWER','AI_AGENT')")
    public Page<QuestionResponse> list(UUID clientId, String topic, Pageable pageable) {
        return bank.list(clientId, topic, null, pageable);
    }

    @PreAuthorize("hasAnyRole('ADMIN','MARKETER','SUPPORTER','REVIEWER','AI_AGENT')")
    public QuestionResponse getById(UUID id) {
        return bank.get(id);
    }

    /** The client is checked but not stored: a question's client comes from the sessions it is linked to. */
    @PreAuthorize("hasRole('ADMIN')")
    public QuestionResponse create(CreateQuestionRequest request) {
        clientRepository.findById(request.clientId())
                .orElseThrow(() -> new NotFoundException("Client not found"));
        return bank.create(request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(value = CacheConfig.QUESTIONS_BY_SESSION, allEntries = true)
    public QuestionResponse update(UUID id, UpdateQuestionRequest request) {
        return bank.update(id, request);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(value = CacheConfig.QUESTIONS_BY_SESSION, allEntries = true)
    public void softDelete(UUID id) {
        bank.retire(id);
    }
}
