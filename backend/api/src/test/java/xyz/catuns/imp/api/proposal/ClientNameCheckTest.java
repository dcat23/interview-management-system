package xyz.catuns.imp.api.proposal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Whole words, case ignored (test plan F7 to F10, F12, F18). */
class ClientNameCheckTest {

    @ParameterizedTest(name = "{1} in \"{0}\": {2}")
    @CsvSource(delimiter = '|', value = {
            "At JP Morgan Chase, how do you...  | JP Morgan Chase | true",
            "At JP   Morgan\tChase we...         | JP Morgan Chase | true",
            "How would you purchase...           | Chase           | false",
            "jpmc                                | JPMC            | true",
            "At CHASE we use...                  | Chase           | true",
            "Which Target platform do you build? | Target          | true",
            "Targeting the right users           | Target          | false",
            "How do you tune Oracle queries?     | Oracle          | true",
            "AT&T's network                      | AT&T            | true",
            "Café2 rewrites                      | Café            | false",
    })
    void wholeWordsIgnoringCase(String text, String clientName, boolean hit) {
        assertThat(ClientNameCheck.inText(clientName, text.trim())).isEqualTo(hit);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "How does Spring's IoC work, or not? | how or does or spring or ioc or work or not",
            "a an                                | ",
    })
    void searchesForAnyWord(String body, String query) {
        assertThat(QuestionProposalService.anyWordQuery(body)).isEqualTo(query);
    }
}
