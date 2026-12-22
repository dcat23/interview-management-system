package xyz.catuns.imp.api.questionbank;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * The question bank, faked in-process, for tests that read or write questions: IMS keeps no
 * questions of its own. Import it next to {@code TestcontainersConfiguration}; the classes that do
 * share one context and one fake, and each resets it ({@link FakeQuestionBank#reset}) before a test.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeQuestionBankConfiguration {

    @Bean(destroyMethod = "stop")
    FakeQuestionBank fakeQuestionBank() {
        return new FakeQuestionBank();
    }

    @Bean
    DynamicPropertyRegistrar questionBankUrl(FakeQuestionBank fakeQuestionBank) {
        return registry -> registry.add("spring.http.serviceclient.question-bank.base-url", fakeQuestionBank::url);
    }
}
