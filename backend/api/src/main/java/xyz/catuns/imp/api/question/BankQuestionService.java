package xyz.catuns.imp.api.question;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import xyz.catuns.imp.api.question.dto.CreateQuestionRequest;
import xyz.catuns.imp.api.question.dto.QuestionResponse;
import xyz.catuns.imp.api.question.dto.UpdateQuestionRequest;
import xyz.catuns.imp.api.question.repository.QuestionUse;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;
import xyz.catuns.imp.api.questionbank.QuestionBank;
import xyz.catuns.imp.api.questionbank.QuestionBankClient;
import xyz.catuns.imp.api.questionbank.QuestionBankException;
import xyz.catuns.imp.api.questionbank.QuestionBankProperties;
import xyz.catuns.imp.api.questionbank.dto.BankQuestion;
import xyz.catuns.imp.api.questionbank.dto.BankSearchPage;
import xyz.catuns.imp.api.questionbank.dto.QuestionBodyRequest;
import xyz.catuns.imp.api.questionbank.dto.TagsRequest;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The question module's reads and writes against the question bank, used by the IMS services
 * while {@code ims.question-bank.enabled} is on. Callers keep their own authorization; the bank
 * checks again with the caller's identity.
 * <p>
 * IMS's question shape is kept, mapped this way:
 * <ul>
 *   <li>{@code topic} is the bank's tags: split on commas when written, joined with ", " when read;</li>
 *   <li>{@code clientId} and {@code round} come from the sessions a question was asked in
 *       ({@link QuestionUse}). They are filled only where the read is for one client; a create
 *       checks the client but stores neither, since the session already holds them;</li>
 *   <li>{@code updatedBy} and {@code updatedAt} are null: the bank keeps them in its audit.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class BankQuestionService {

    /** A search filtered by client looks through at most this many bank results. */
    static final int CLIENT_SEARCH_LIMIT = 1000;
    private static final int BANK_PAGE_MAX = 100;

    private final QuestionBankProperties properties;
    private final QuestionBankClient client;
    private final QuestionBank questionBank;
    private final SessionQuestionRepository sessionQuestionRepository;

    public boolean enabled() {
        return properties.enabled();
    }

    /**
     * Active questions, optionally for one client (asked in its sessions), with a topic (all its
     * tags, ignoring case) and a full-text query ({@code q}, ranked by the bank).
     */
    public Page<QuestionResponse> list(UUID clientId, String topic, String q, Pageable pageable) {
        String tags = tagsParam(topic);
        String query = isBlank(q) ? null : q;
        if (clientId == null) {
            BankSearchPage page = client.search(query, tags, null, false,
                    pageable.getPageNumber(), Math.min(pageable.getPageSize(), BANK_PAGE_MAX));
            return new PageImpl<>(page.items().stream().map(b -> toResponse(b, null, null)).toList(),
                    pageable, page.total());
        }

        Map<UUID, Set<String>> rounds = roundsByQuestion(sessionQuestionRepository.findQuestionUsesByClient(clientId));
        List<BankQuestion> matches;
        if (query != null) {
            matches = searchAll(query, tags).stream().filter(b -> rounds.containsKey(b.id())).toList();
        } else {
            List<String> wanted = tags(topic);
            matches = questionBank.getAll(List.copyOf(rounds.keySet())).items().stream()
                    .filter(BankQuestion::isActive)
                    .filter(b -> hasTags(b, wanted))
                    .sorted(Comparator.comparing(BankQuestion::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        }
        int from = (int) Math.min(pageable.getOffset(), matches.size());
        int to = Math.min(from + pageable.getPageSize(), matches.size());
        List<QuestionResponse> content = matches.subList(from, to).stream()
                .map(b -> toResponse(b, clientId, String.join(", ", rounds.get(b.id()))))
                .toList();
        return new PageImpl<>(content, pageable, matches.size());
    }

    public QuestionResponse get(UUID id) {
        return toResponse(client.get(id), null, null);
    }

    /** The client is checked by the caller; it and the round are not stored (see the class notes). */
    public QuestionResponse create(CreateQuestionRequest request) {
        return toResponse(createQuestion(request.body(), request.topic()), null, null);
    }

    /** A question for a session: body and topic go to the bank; the link stays in IMS. */
    public UUID createForSession(String body, String topic) {
        return createQuestion(body, topic).id();
    }

    /** {@code body} adds a version when it differs; {@code topic} replaces the tags; {@code round} is the session's. */
    public QuestionResponse update(UUID id, UpdateQuestionRequest request) {
        BankQuestion question = null;
        if (request.body() != null) {
            question = client.updateBody(id, new QuestionBodyRequest(request.body(), null));
        }
        if (request.topic() != null) {
            question = client.replaceTags(id, new TagsRequest(tags(request.topic())));
        }
        return toResponse(question != null ? question : client.get(id), null, null);
    }

    public void retire(UUID id) {
        client.retire(id);
    }

    /** The question, if the bank has it and it is active; otherwise not found. */
    public BankQuestion requireActive(UUID id) {
        try {
            BankQuestion question = client.get(id);
            if (question.isActive()) {
                return question;
            }
        } catch (QuestionBankException e) {
            if (e.status() != 404) {
                throw e;
            }
        }
        throw new NotFoundException("Question not found or inactive");
    }

    /** The bank's best {@code limit} active questions for a search query, ranked by the bank. */
    public List<BankQuestion> search(String q, int limit) {
        return client.search(q, null, null, false, 0, Math.min(limit, BANK_PAGE_MAX)).items();
    }

    /** Current versions by ID, with tags; IDs the bank does not have are absent. */
    public Map<UUID, BankQuestion> byId(List<UUID> ids) {
        return questionBank.getAll(ids).items().stream()
                .collect(Collectors.toMap(BankQuestion::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    /** One row per active question, client and round it was asked in, for the Markdown exports. */
    public List<ExportRow> exportRows(UUID clientId) {
        List<QuestionUse> uses = clientId == null
                ? sessionQuestionRepository.findQuestionUses()
                : sessionQuestionRepository.findQuestionUsesByClient(clientId);
        Map<UUID, BankQuestion> questions = byId(uses.stream().map(QuestionUse::questionId).distinct().toList());
        List<ExportRow> rows = new ArrayList<>(uses.size());
        for (QuestionUse use : uses) {
            BankQuestion question = questions.get(use.questionId());
            if (question != null && question.isActive()) {
                rows.add(new ExportRow(use.clientId(), topic(question.tags()), use.round(), question.body()));
            }
        }
        return rows;
    }

    public record ExportRow(UUID clientId, String topic, String round, String body) {
    }

    private BankQuestion createQuestion(String body, String topic) {
        return client.create(new QuestionBodyRequest(body, tags(topic)));
    }

    /** Ranked bank results for a query, up to {@link #CLIENT_SEARCH_LIMIT}. */
    private List<BankQuestion> searchAll(String query, String tags) {
        List<BankQuestion> results = new ArrayList<>();
        for (int page = 0; results.size() < CLIENT_SEARCH_LIMIT; page++) {
            BankSearchPage found = client.search(query, tags, null, false, page, BANK_PAGE_MAX);
            results.addAll(found.items());
            if (found.items().size() < BANK_PAGE_MAX || results.size() >= found.total()) {
                break;
            }
        }
        return results;
    }

    private static Map<UUID, Set<String>> roundsByQuestion(List<QuestionUse> uses) {
        Map<UUID, Set<String>> rounds = new LinkedHashMap<>();
        for (QuestionUse use : uses) {
            rounds.computeIfAbsent(use.questionId(), id -> new TreeSet<>(String.CASE_INSENSITIVE_ORDER)).add(use.round());
        }
        return rounds;
    }

    private static boolean hasTags(BankQuestion question, List<String> wanted) {
        if (wanted.isEmpty()) {
            return true;
        }
        Set<String> have = question.tags() == null ? Set.of() : question.tags().stream()
                .map(t -> t.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return wanted.stream().allMatch(t -> have.contains(t.toLowerCase(Locale.ROOT)));
    }

    /** IMS's one topic string as bank tags: comma-separated, trimmed, no blanks or repeats. */
    public static List<String> tags(String topic) {
        if (isBlank(topic)) {
            return List.of();
        }
        return List.copyOf(Arrays.stream(topic.split(","))
                .map(String::trim).filter(t -> !t.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    public static String topic(List<String> tags) {
        return tags == null || tags.isEmpty() ? null : String.join(", ", tags);
    }

    private static String tagsParam(String topic) {
        List<String> tags = tags(topic);
        return tags.isEmpty() ? null : String.join(",", tags);
    }

    private static QuestionResponse toResponse(BankQuestion b, UUID clientId, String round) {
        return new QuestionResponse(b.id(), clientId, topic(b.tags()), round, b.body(), b.version(),
                b.isActive(), b.createdBy(), null, b.createdAt(), null);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
