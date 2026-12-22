package xyz.catuns.imp.api.mcp;

import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerProperties;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import xyz.catuns.imp.api.client.ClientService;
import xyz.catuns.imp.api.proposal.BulkProposalService;
import xyz.catuns.imp.api.proposal.QuestionProposalService;
import xyz.catuns.imp.api.question.QuestionSearchService;
import xyz.catuns.imp.api.question.SessionQuestionService;
import xyz.catuns.imp.api.session.InterviewSessionService;
import xyz.catuns.imp.api.user.UserService;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the MCP tool metadata actually emitted for the connector: the six read-only lookups get
 * {@code readOnlyHint: true, destructiveHint: false}, and the two mutating tools get
 * {@code readOnlyHint: false} — see {@link McpToolConfig}. Before the fix, every tool's
 * {@code McpSchema.Tool#annotations()} was {@code null} (Spring AI's default
 * {@code ToolCallbackConverterAutoConfiguration} never sets them), which is why connectors that
 * gate write confirmation on {@code readOnlyHint} required confirmation for every tool call.
 */
class McpToolConfigTest {

    private static final List<String> READ_ONLY_TOOL_NAMES = List.of(
            "search_clients", "search_sessions", "search_questions", "search_candidates",
            "get_session", "list_session_questions", "check_new_questions", "list_session_proposals");

    private static final List<String> WRITE_TOOL_NAMES = List.of(
            "add_questions_to_session", "link_existing_question", "propose_questions");

    private final McpToolConfig config = new McpToolConfig();

    private List<McpServerFeatures.SyncToolSpecification> syncTools() {
        LookupTools lookupTools = new LookupTools(Mockito.mock(ClientService.class), Mockito.mock(UserService.class),
                Mockito.mock(InterviewSessionService.class), Mockito.mock(QuestionSearchService.class),
                Mockito.mock(SessionQuestionService.class));
        QuestionWriteTools questionWriteTools = new QuestionWriteTools(Mockito.mock(SessionQuestionService.class));
        ProposalTools proposalTools = new ProposalTools(Mockito.mock(QuestionProposalService.class),
                Mockito.mock(BulkProposalService.class));

        ToolCallbackProvider provider = MethodToolCallbackProvider.builder()
                .toolObjects(lookupTools, questionWriteTools, proposalTools)
                .build();

        return config.syncTools(provider, new McpServerProperties());
    }

    @Test
    void exposesAllElevenTools() {
        List<McpServerFeatures.SyncToolSpecification> tools = syncTools();

        assertThat(tools).extracting(spec -> spec.tool().name())
                .containsExactlyInAnyOrder("search_clients", "search_sessions", "search_questions",
                        "search_candidates", "get_session", "list_session_questions",
                        "add_questions_to_session", "link_existing_question",
                        "check_new_questions", "propose_questions", "list_session_proposals");
    }

    @Test
    @SuppressWarnings("unchecked")
    void proposedQuestionSchemaDescribesItsFields() {
        Map<String, Object> schema = syncTools().stream()
                .filter(spec -> spec.tool().name().equals("propose_questions"))
                .findFirst().orElseThrow().tool().inputSchema();

        assertThat((List<Object>) schema.get("required")).containsExactlyInAnyOrder("sessionId", "questions");
        assertThat(schema.toString()).contains("body", "tags", "notes", "displayOrder", "put them in notes");
    }

    @ParameterizedTest
    @ValueSource(strings = { "add_questions_to_session", "propose_questions" })
    @SuppressWarnings("unchecked")
    void optionalItemFieldsAreNotRequired(String toolName) {
        Map<String, Object> schema = syncTools().stream()
                .filter(spec -> spec.tool().name().equals(toolName))
                .findFirst().orElseThrow().tool().inputSchema();
        Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
        Map<String, Object> item = (Map<String, Object>) ((Map<String, Object>) properties.get("questions")).get("items");
        List<Object> required = (List<Object>) item.get("required");

        assertThat(required).doesNotContain("displayOrder", "notes");
        assertThat(required).contains("body");
    }

    @ParameterizedTest
    @ValueSource(strings = { "search_clients", "search_sessions", "search_questions", "search_candidates",
            "get_session", "list_session_questions", "check_new_questions", "list_session_proposals" })
    void readOnlyToolsAreAnnotatedReadOnly(String toolName) {
        McpSchema.ToolAnnotations annotations = annotationsFor(toolName);

        assertThat(annotations).isNotNull();
        assertThat(annotations.readOnlyHint()).isTrue();
        assertThat(annotations.destructiveHint()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "add_questions_to_session", "link_existing_question", "propose_questions" })
    void writeToolsAreNotAnnotatedReadOnly(String toolName) {
        McpSchema.ToolAnnotations annotations = annotationsFor(toolName);

        assertThat(annotations).isNotNull();
        assertThat(annotations.readOnlyHint()).isFalse();
    }

    private McpSchema.ToolAnnotations annotationsFor(String toolName) {
        Map<String, McpServerFeatures.SyncToolSpecification> byName = syncTools().stream()
                .collect(java.util.stream.Collectors.toMap(spec -> spec.tool().name(), spec -> spec));
        assertThat(byName).containsKey(toolName);
        return byName.get(toolName).tool().annotations();
    }
}
