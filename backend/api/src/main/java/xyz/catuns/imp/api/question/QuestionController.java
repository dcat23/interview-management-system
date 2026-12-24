package xyz.catuns.imp.api.question;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import xyz.catuns.imp.api.common.dto.PageResponse;
import xyz.catuns.imp.api.question.dto.CreateQuestionRequest;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;
import xyz.catuns.imp.api.question.dto.QuestionResponse;
import xyz.catuns.imp.api.question.dto.ReorderQuestionsRequest;
import xyz.catuns.imp.api.question.dto.SessionPrepResponse;
import xyz.catuns.imp.api.question.dto.SessionQuestionResponse;
import xyz.catuns.imp.api.question.dto.UpdateQuestionRequest;

@RestController
@RequiredArgsConstructor
public class QuestionController {

    private final QuestionService questionService;
    private final QuestionSearchService questionSearchService;
    private final SessionQuestionService sessionQuestionService;
    private final QuestionExportService questionExportService;
    private final SessionPrepService sessionPrepService;

    @PostMapping("/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public QuestionResponse create(@Valid @RequestBody CreateQuestionRequest request) {
        return questionService.create(request);
    }

    @GetMapping("/questions")
    public PageResponse<QuestionResponse> list(
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        if (q != null && !q.isBlank()) {
            return PageResponse.from(questionSearchService.search(q, clientId, pageable));
        }
        return PageResponse.from(questionService.list(clientId, topic, pageable));
    }

    @GetMapping("/questions/{id}")
    public QuestionResponse getById(@PathVariable UUID id) {
        return questionService.getById(id);
    }

    @GetMapping(value = "/questions/export", produces = "text/markdown")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) UUID clientId) {
        return markdownAttachment(questionExportService.exportByClient(clientId), "questions-by-client");
    }

    @GetMapping(value = "/questions/export/by-topic", produces = "text/markdown")
    public ResponseEntity<byte[]> exportByTopic(@RequestParam(required = false) UUID clientId) {
        return markdownAttachment(questionExportService.exportByTopic(clientId), "questions-by-topic");
    }

    private ResponseEntity<byte[]> markdownAttachment(String markdown, String filenamePrefix) {
        byte[] body = markdown.getBytes(StandardCharsets.UTF_8);
        String filename = filenamePrefix + "-" + LocalDate.now() + ".md";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/markdown; charset=UTF-8"))
                .body(body);
    }

    @PatchMapping("/questions/{id}")
    public QuestionResponse update(@PathVariable UUID id,
                                   @RequestBody UpdateQuestionRequest request) {
        return questionService.update(id, request);
    }

    @DeleteMapping("/questions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void softDelete(@PathVariable UUID id) {
        questionService.softDelete(id);
    }

    @PostMapping("/sessions/{sessionId}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionQuestionResponse link(@PathVariable UUID sessionId,
                                        @Valid @RequestBody LinkQuestionRequest request) {
        return sessionQuestionService.link(sessionId, request);
    }

    @GetMapping("/sessions/{sessionId}/questions")
    public List<SessionQuestionResponse> listBySession(@PathVariable UUID sessionId, Authentication authentication) {
        return sessionPrepService.sessionQuestions(sessionId, authentication);
    }

    /** The questions of every session with the same client and round, each once (see {@link SessionPrepService}). */
    @GetMapping("/sessions/{sessionId}/prep")
    public SessionPrepResponse prep(@PathVariable UUID sessionId, Authentication authentication) {
        return sessionPrepService.prep(sessionId, authentication);
    }

    @PutMapping("/sessions/{sessionId}/questions/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorder(@PathVariable UUID sessionId, @Valid @RequestBody ReorderQuestionsRequest request) {
        sessionQuestionService.reorder(sessionId, request);
    }

    @DeleteMapping("/sessions/{sessionId}/questions/{questionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@PathVariable UUID sessionId, @PathVariable UUID questionId) {
        sessionQuestionService.unlink(sessionId, questionId);
    }
}
