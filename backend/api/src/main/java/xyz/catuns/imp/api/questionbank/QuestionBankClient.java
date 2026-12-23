package xyz.catuns.imp.api.questionbank;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;
import xyz.catuns.imp.api.questionbank.dto.BankQuestion;
import xyz.catuns.imp.api.questionbank.dto.BankSearchPage;
import xyz.catuns.imp.api.questionbank.dto.BatchGetRequest;
import xyz.catuns.imp.api.questionbank.dto.BatchGetResponse;
import xyz.catuns.imp.api.questionbank.dto.QuestionBodyRequest;
import xyz.catuns.imp.api.questionbank.dto.TagsRequest;

import java.util.UUID;

/**
 * The question bank's question endpoints (its docs/schemas/rest-api-reference.md), in the HTTP
 * service group {@value QuestionBankClientConfig#GROUP}. Calls carry the caller's identity
 * (see BankTokenInterceptor). Errors arrive as {@link QuestionBankException}; an outage or an
 * open circuit as {@link QuestionBankUnavailableException}.
 */
@HttpExchange("/api/v1")
public interface QuestionBankClient {

    @PostExchange("/questions")
    BankQuestion create(@RequestBody QuestionBodyRequest request);

    /** Adds a version only when the trimmed body differs. */
    @PutExchange("/questions/{id}")
    BankQuestion updateBody(@PathVariable UUID id, @RequestBody QuestionBodyRequest request);

    @PutExchange("/questions/{id}/tags")
    BankQuestion replaceTags(@PathVariable UUID id, @RequestBody TagsRequest request);

    /** Idempotent; nothing is deleted. */
    @PostExchange("/questions/{id}/retire")
    BankQuestion retire(@PathVariable UUID id);

    @GetExchange("/questions/{id}")
    BankQuestion get(@PathVariable UUID id);

    /** At most {@link BatchGetRequest#MAX_IDS} IDs: use {@link QuestionBank#getAll} for more. */
    @PostExchange("/questions:batch-get")
    BatchGetResponse batchGet(@RequestBody BatchGetRequest request);

    /**
     * @param tags    comma-separated labels, at most 20
     * @param tagMode {@code all} (default) or {@code any}
     */
    @GetExchange("/questions")
    BankSearchPage search(@RequestParam(required = false) String q,
                          @RequestParam(required = false) String tags,
                          @RequestParam(required = false) String tagMode,
                          @RequestParam(required = false) Boolean includeRetired,
                          @RequestParam(required = false) Integer page,
                          @RequestParam(required = false) Integer size);
}
