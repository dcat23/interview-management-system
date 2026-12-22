package xyz.catuns.imp.api.proposal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.entity.NameMatchMode;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.config.CacheConfig;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.proposal.dto.ApproveProposalRequest;
import xyz.catuns.imp.api.proposal.dto.BulkCheckRequest;
import xyz.catuns.imp.api.proposal.dto.BulkCheckResponse;
import xyz.catuns.imp.api.proposal.dto.BulkCheckRow;
import xyz.catuns.imp.api.proposal.dto.BulkProposalRow;
import xyz.catuns.imp.api.proposal.dto.CheckProposalRequest;
import xyz.catuns.imp.api.proposal.dto.ClientNameHit;
import xyz.catuns.imp.api.proposal.dto.CreateProposalRequest;
import xyz.catuns.imp.api.proposal.dto.ProposalCheckResponse;
import xyz.catuns.imp.api.proposal.dto.ProposalMatch;
import xyz.catuns.imp.api.proposal.dto.ProposalResponse;
import xyz.catuns.imp.api.proposal.dto.RejectProposalRequest;
import xyz.catuns.imp.api.proposal.entity.ProposalStatus;
import xyz.catuns.imp.api.proposal.entity.QuestionProposal;
import xyz.catuns.imp.api.proposal.repository.QuestionProposalRepository;
import xyz.catuns.imp.api.question.BankQuestionService;
import xyz.catuns.imp.api.question.dto.CreateQuestionRequest;
import xyz.catuns.imp.api.question.entity.Question;
import xyz.catuns.imp.api.question.entity.SessionQuestion;
import xyz.catuns.imp.api.question.mapper.QuestionMapper;
import xyz.catuns.imp.api.question.repository.QuestionRepository;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;
import xyz.catuns.imp.api.questionbank.QuestionBankUnavailableException;
import xyz.catuns.imp.api.questionbank.dto.BankQuestion;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.BadRequestException;
import xyz.catuns.spring.base.exception.controller.ConflictException;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Question proposals: how new questions enter the bank. A draft is first compared with existing
 * questions (so a close one can be linked instead) and checked for client names; then it waits as
 * {@code PENDING} until a reviewer approves it, which posts it to the bank with the reviewer's
 * identity and links it to the proposal's session, or rejects it with a reason.
 * <p>
 * With {@code ims.question-bank.enabled} off, matches and approved questions use IMS's own
 * question table, so the flow works before the switch.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuestionProposalService {

    /** How many close questions a check returns and a proposal keeps. */
    static final int MATCH_LIMIT = 5;
    /** Words used to search for close questions; the rest of a long draft adds little. */
    private static final int MATCH_WORDS = 30;

    private final QuestionProposalRepository proposalRepository;
    private final InterviewSessionRepository sessionRepository;
    private final SessionQuestionRepository sessionQuestionRepository;
    private final QuestionRepository questionRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final QuestionMapper questionMapper;
    private final BankQuestionService bank;
    private final ClientNameCheck clientNameCheck;

    /** Who may propose for {@code #request.sessionId()}; {@link BulkProposalService} uses it too. */
    static final String PROPOSER = "hasRole('ADMIN') or hasRole('AI_AGENT') " +
            "or (hasRole('SUPPORTER') and @sessionQuestionService.isAssignedSupporter(#request.sessionId(), authentication.name))";

    /** What submitting would find, without saving anything. */
    @PreAuthorize(PROPOSER)
    public ProposalCheckResponse check(CheckProposalRequest request) {
        InterviewSession session = requireSession(request.sessionId());
        List<String> tags = draftTags(request.tags(), session);
        List<ClientNameHit> hits = clientNameCheck.check(request.body(), tags);
        return new ProposalCheckResponse(closest(request.body()), hits, blocks(hits));
    }

    /**
     * The bulk upload's review list: for each row, the close questions, client-name hits and the
     * proposed action. Saves nothing (test plan F16); the uploader applies their choices with
     * {@link BulkProposalService#apply}.
     */
    @PreAuthorize(PROPOSER)
    public BulkCheckResponse checkBulk(BulkCheckRequest request) {
        InterviewSession session = requireSession(request.sessionId());
        Set<UUID> linked = sessionQuestionRepository.findBySessionIdOrderByDisplayOrder(session.getId()).stream()
                .map(SessionQuestion::getQuestionId).collect(Collectors.toSet());
        Map<String, Integer> firstRow = new HashMap<>();
        List<BulkCheckRow> rows = new ArrayList<>(request.rows().size());
        for (int i = 0; i < request.rows().size(); i++) {
            rows.add(checkRow(i, request.rows().get(i), session, linked, firstRow));
        }
        Map<BulkCheckRow.Action, Integer> counts = new EnumMap<>(BulkCheckRow.Action.class);
        for (BulkCheckRow.Action action : BulkCheckRow.Action.values()) {
            counts.put(action, 0);
        }
        rows.forEach(row -> counts.merge(row.action(), 1, Integer::sum));
        return new BulkCheckResponse(rows, counts);
    }

    private BulkCheckRow checkRow(int index, BulkProposalRow row, InterviewSession session, Set<UUID> linked,
                                  Map<String, Integer> firstRow) {
        if (row == null || row.body() == null || row.body().isBlank()) {
            return new BulkCheckRow(index, row != null ? row.body() : null, List.of(), row != null ? row.notes() : null,
                    BulkCheckRow.Action.INVALID, null, null, null, List.of(), List.of(), "Question text is required");
        }
        String body = row.body().trim();
        List<String> tags = draftTags(row.tags(), session);
        String notes = blankToNull(row.notes());
        Integer earlier = firstRow.putIfAbsent(normalize(body), index);
        if (earlier != null) {
            return new BulkCheckRow(index, body, tags, notes, BulkCheckRow.Action.DUPLICATE, null, null, earlier,
                    List.of(), List.of(), null);
        }
        List<ClientNameHit> hits = clientNameCheck.check(body, tags);
        List<ProposalMatch> matches = closest(body);
        UUID same = matches.stream().filter(ProposalMatch::sameText).map(ProposalMatch::id).findFirst().orElse(null);
        // Linking adds no text to the bank, so a same-text match wins even over a client name.
        if (same != null) {
            return new BulkCheckRow(index, body, tags, notes,
                    linked.contains(same) ? BulkCheckRow.Action.ALREADY_LINKED : BulkCheckRow.Action.LINK,
                    same, null, null, matches, hits, null);
        }
        var pending = proposalRepository.findPendingDraft(session.getId(), body);
        if (pending.isPresent()) {
            return new BulkCheckRow(index, body, tags, notes, BulkCheckRow.Action.ALREADY_PENDING, null,
                    pending.get().getId(), null, matches, hits, null);
        }
        return new BulkCheckRow(index, body, tags, notes,
                blocks(hits) ? BulkCheckRow.Action.BLOCKED : BulkCheckRow.Action.PROPOSE,
                null, null, null, matches, hits, null);
    }

    /**
     * Saves a {@code PENDING} proposal, or answers the one already pending for the same draft in
     * the session. Refused with {@link ClientNameBlockedException} when the draft names a client
     * in {@code BLOCK} mode.
     */
    @PreAuthorize(PROPOSER)
    @Transactional
    public Submitted submit(CreateProposalRequest request, Authentication authentication) {
        InterviewSession session = requireSession(request.sessionId());
        String body = request.body().trim();
        var existing = proposalRepository.findPendingDraft(session.getId(), body);
        if (existing.isPresent()) {
            return new Submitted(toResponses(List.of(existing.get())).getFirst(), false);
        }
        List<String> tags = draftTags(request.tags(), session);
        List<ClientNameHit> hits = clientNameCheck.check(body, tags);
        if (blocks(hits)) {
            throw new ClientNameBlockedException(blocking(hits));
        }

        QuestionProposal proposal = new QuestionProposal();
        proposal.setSessionId(session.getId());
        proposal.setDraftBody(body);
        proposal.setDraftTags(new ArrayList<>(tags));
        proposal.setNotes(blankToNull(request.notes()));
        proposal.setDisplayOrder(request.displayOrder() != null ? request.displayOrder() : 0);
        proposal.setMatchedQuestionIds(new ArrayList<>(closest(body).stream().map(ProposalMatch::id).toList()));
        proposal.setWarnedClientIds(new ArrayList<>(warned(hits)));
        proposal.setProposedBy(userId(authentication));
        try {
            proposal = proposalRepository.saveAndFlush(proposal);
        } catch (DataIntegrityViolationException e) {
            // Submitted twice at once: the other request saved the same draft first.
            throw new ConflictException("The same question is already waiting for review in this session");
        }
        return new Submitted(toResponses(List.of(proposal)).getFirst(), true);
    }

    public record Submitted(ProposalResponse proposal, boolean created) {
    }

    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    public Page<ProposalResponse> list(ProposalStatus status, Pageable pageable) {
        Page<QuestionProposal> page = status == null
                ? proposalRepository.findAll(pageable)
                : proposalRepository.findByStatus(status, pageable);
        List<ProposalResponse> responses = toResponses(page.getContent());
        Map<UUID, ProposalResponse> byId = responses.stream()
                .collect(Collectors.toMap(ProposalResponse::id, Function.identity()));
        return page.map(p -> byId.get(p.getId()));
    }

    /** Every proposal for the session, newest first, so its supporter can see what waits for review. */
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER','AI_AGENT') " +
            "or (hasRole('SUPPORTER') and @sessionQuestionService.isAssignedSupporter(#sessionId, authentication.name))")
    public List<ProposalResponse> listBySession(UUID sessionId) {
        requireSession(sessionId);
        return toResponses(proposalRepository.findBySessionIdOrderByCreatedAtDesc(sessionId));
    }

    @PreAuthorize("isAuthenticated()")
    @PostAuthorize("hasAnyRole('ADMIN','REVIEWER') or @questionProposalService.isUser(returnObject.proposedBy().id(), authentication.name)")
    public ProposalResponse get(UUID id) {
        return toResponses(List.of(proposalRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Proposal not found")))).getFirst();
    }

    /**
     * Posts the draft (with the reviewer's edits, checked again) to the bank as the reviewer,
     * links it to the session and marks the proposal {@code APPROVED}. If the bank refuses, nothing
     * changes in IMS and the proposal stays pending.
     */
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    @Transactional
    @CacheEvict(value = CacheConfig.QUESTIONS_BY_SESSION, key = "#result.sessionId()")
    public ProposalResponse approve(UUID id, ApproveProposalRequest request, Authentication authentication) {
        QuestionProposal proposal = requirePending(id);
        InterviewSession session = requireSession(proposal.getSessionId());
        if (request != null && (request.body() != null || request.tags() != null)) {
            if (request.body() != null) {
                if (request.body().isBlank()) {
                    throw new BadRequestException("body must not be blank");
                }
                proposal.setDraftBody(request.body().trim());
            }
            if (request.tags() != null) {
                proposal.setDraftTags(new ArrayList<>(draftTags(request.tags(), session)));
            }
            List<ClientNameHit> hits = clientNameCheck.check(proposal.getDraftBody(), proposal.getDraftTags());
            if (blocks(hits)) {
                throw new ClientNameBlockedException(blocking(hits));
            }
            proposal.setWarnedClientIds(new ArrayList<>(warned(hits)));
        }
        UUID reviewer = userId(authentication);

        UUID questionId = createQuestion(proposal, session, reviewer);
        SessionQuestion link = new SessionQuestion();
        link.setSessionId(session.getId());
        link.setQuestionId(questionId);
        link.setDisplayOrder(proposal.getDisplayOrder());
        link.setNotes(proposal.getNotes());
        sessionQuestionRepository.save(link);

        proposal.setStatus(ProposalStatus.APPROVED);
        proposal.setCreatedQuestionId(questionId);
        proposal.setReviewedBy(reviewer);
        proposal.setReviewedAt(Instant.now());
        log.info("Proposal {} approved: question {} linked to session {}", proposal.getId(), questionId, session.getId());
        return toResponses(List.of(proposalRepository.save(proposal))).getFirst();
    }

    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    @Transactional
    public ProposalResponse reject(UUID id, RejectProposalRequest request, Authentication authentication) {
        QuestionProposal proposal = requirePending(id);
        proposal.setStatus(ProposalStatus.REJECTED);
        proposal.setRejectionReason(request.reason().trim());
        proposal.setReviewedBy(userId(authentication));
        proposal.setReviewedAt(Instant.now());
        return toResponses(List.of(proposalRepository.save(proposal))).getFirst();
    }

    public boolean isUser(UUID userId, String email) {
        return userId != null && userRepository.findByEmail(email).map(u -> userId.equals(u.getId())).orElse(false);
    }

    private UUID createQuestion(QuestionProposal proposal, InterviewSession session, UUID reviewer) {
        String topic = BankQuestionService.topic(proposal.getDraftTags());
        if (bank.enabled()) {
            // As the reviewer: IMS relays their token, so the bank's createdBy and audit name them.
            return bank.createForSession(proposal.getDraftBody(), topic);
        }
        InterviewProcess process = session.getProcess();
        Question question = questionMapper.toEntity(new CreateQuestionRequest(
                process.getClientId(), topic != null ? topic : process.getTechnology(),
                session.getRound(), proposal.getDraftBody()));
        question.setCreatedBy(reviewer);
        return questionRepository.save(question).getId();
    }

    /** Close active questions, best first: any of the draft's words, ranked by the search. */
    private List<ProposalMatch> closest(String body) {
        String q = anyWordQuery(body);
        if (q == null) {
            return List.of();
        }
        String draft = normalize(body);
        if (bank.enabled()) {
            return bank.search(q, MATCH_LIMIT).stream()
                    .map(b -> new ProposalMatch(b.id(), b.body(), BankQuestionService.topic(b.tags()),
                            draft.equals(normalize(b.body()))))
                    .toList();
        }
        return questionRepository.findClosest(q, MATCH_LIMIT).stream()
                .map(local -> new ProposalMatch(local.getId(), local.getBody(), local.getTopic(),
                        draft.equals(normalize(local.getBody()))))
                .toList();
    }

    /** {@code websearch_to_tsquery} syntax: the draft's distinct words of 3 letters or more, joined by {@code or}. */
    static String anyWordQuery(String body) {
        if (body == null) {
            return null;
        }
        Set<String> words = new LinkedHashSet<>();
        for (String word : body.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (word.length() >= 3 && !word.equals("or") && words.size() < MATCH_WORDS) {
                words.add(word);
            }
        }
        return words.isEmpty() ? null : String.join(" or ", words);
    }

    static String normalize(String body) {
        return body == null ? "" : body.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** Trimmed, without blanks or repeats (case ignored); the session's technology when none are left. */
    private static List<String> draftTags(List<String> tags, InterviewSession session) {
        Map<String, String> distinct = new LinkedHashMap<>();
        if (tags != null) {
            for (String tag : tags) {
                // A comma would split the tag in IMS's topic string.
                for (String part : tag == null ? new String[0] : tag.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) {
                        distinct.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
                    }
                }
            }
        }
        if (distinct.isEmpty()) {
            String technology = session.getProcess() != null ? session.getProcess().getTechnology() : null;
            return technology == null || technology.isBlank() ? List.of() : List.of(technology.trim());
        }
        return List.copyOf(distinct.values());
    }

    private static boolean blocks(List<ClientNameHit> hits) {
        return hits.stream().anyMatch(h -> h.mode() == NameMatchMode.BLOCK);
    }

    private static List<ClientNameHit> blocking(List<ClientNameHit> hits) {
        return hits.stream().filter(h -> h.mode() == NameMatchMode.BLOCK).toList();
    }

    private static List<UUID> warned(List<ClientNameHit> hits) {
        return hits.stream().filter(h -> h.mode() == NameMatchMode.WARN)
                .map(ClientNameHit::clientId).distinct().toList();
    }

    private QuestionProposal requirePending(UUID id) {
        QuestionProposal proposal = proposalRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Proposal not found"));
        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new ConflictException("Proposal already " + proposal.getStatus().name().toLowerCase(Locale.ROOT));
        }
        return proposal;
    }

    private InterviewSession requireSession(UUID id) {
        return sessionRepository.findById(id).orElseThrow(() -> new NotFoundException("Session not found"));
    }

    private UUID userId(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .map(User::getId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    /** One lookup each for sessions, clients, people and matched questions, whatever the page size. */
    private List<ProposalResponse> toResponses(Collection<QuestionProposal> proposals) {
        if (proposals.isEmpty()) {
            return List.of();
        }
        Map<UUID, InterviewSession> sessions = sessionRepository
                .findAllById(proposals.stream().map(QuestionProposal::getSessionId).distinct().toList())
                .stream().collect(Collectors.toMap(InterviewSession::getId, Function.identity()));
        Set<UUID> clientIds = new LinkedHashSet<>();
        sessions.values().forEach(s -> clientIds.add(s.getProcess().getClientId()));
        proposals.forEach(p -> clientIds.addAll(p.getWarnedClientIds()));
        Map<UUID, Client> clients = clientRepository.findAllById(clientIds).stream()
                .collect(Collectors.toMap(Client::getId, Function.identity()));
        Set<UUID> userIds = new LinkedHashSet<>();
        proposals.forEach(p -> {
            userIds.add(p.getProposedBy());
            if (p.getReviewedBy() != null) {
                userIds.add(p.getReviewedBy());
            }
        });
        Map<UUID, User> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<UUID, ProposalMatch> matches = matchedQuestions(proposals);

        return proposals.stream().map(p -> {
            InterviewSession session = sessions.get(p.getSessionId());
            UUID clientId = session != null ? session.getProcess().getClientId() : null;
            Client client = clientId != null ? clients.get(clientId) : null;
            String draft = normalize(p.getDraftBody());
            List<ProposalMatch> found = p.getMatchedQuestionIds().stream().map(mid -> {
                ProposalMatch m = matches.get(mid);
                return m == null ? new ProposalMatch(mid, null, null, false)
                        : new ProposalMatch(mid, m.body(), m.topic(), draft.equals(normalize(m.body())));
            }).toList();
            List<ClientNameHit> warnings = p.getWarnedClientIds().stream()
                    .map(clients::get).filter(Objects::nonNull)
                    .map(c -> new ClientNameHit(c.getId(), c.getName(), NameMatchMode.WARN,
                            ClientNameCheck.inText(c.getName(), p.getDraftBody())
                                    ? ClientNameHit.Field.BODY : ClientNameHit.Field.TAG))
                    .toList();
            return new ProposalResponse(p.getId(), p.getSessionId(), clientId,
                    client != null ? client.getName() : null, session != null ? session.getRound() : null,
                    p.getDraftBody(), List.copyOf(p.getDraftTags()), p.getNotes(), p.getDisplayOrder(),
                    p.getStatus(), found, warnings, person(users, p.getProposedBy()),
                    person(users, p.getReviewedBy()), p.getReviewedAt(), p.getRejectionReason(),
                    p.getCreatedQuestionId(), p.getCreatedAt());
        }).toList();
    }

    /** Matched questions' text; an unavailable bank leaves it out rather than failing the read. */
    private Map<UUID, ProposalMatch> matchedQuestions(Collection<QuestionProposal> proposals) {
        List<UUID> ids = proposals.stream().flatMap(p -> p.getMatchedQuestionIds().stream()).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        if (bank.enabled()) {
            try {
                return bank.byId(ids).values().stream().collect(Collectors.toMap(BankQuestion::id,
                        b -> new ProposalMatch(b.id(), b.body(), BankQuestionService.topic(b.tags()), false)));
            } catch (QuestionBankUnavailableException e) {
                log.warn("Question bank unavailable; proposals listed without their matches' text");
                return Map.of();
            }
        }
        return questionRepository.findAllById(ids).stream().collect(Collectors.toMap(Question::getId,
                q -> new ProposalMatch(q.getId(), q.getBody(), q.getTopic(), false)));
    }

    private static ProposalResponse.Person person(Map<UUID, User> users, UUID id) {
        if (id == null) {
            return null;
        }
        User user = users.get(id);
        return new ProposalResponse.Person(id, user != null ? user.getName() : null);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
