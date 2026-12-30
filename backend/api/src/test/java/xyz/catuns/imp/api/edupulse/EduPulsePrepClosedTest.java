package xyz.catuns.imp.api.edupulse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import xyz.catuns.imp.api.TestcontainersConfiguration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** As deployed until EduPulse's Auth0 settings are added. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class EduPulsePrepClosedTest {

    @Autowired MockMvc mockMvc;

    @Test
    @DisplayName("without an issuer the endpoint is closed, whatever the token")
    void closed() throws Exception {
        mockMvc.perform(get("/edupulse/prep")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/edupulse/prep").header("Authorization", "Bearer a.b.c")).andExpect(status().is4xxClientError());
    }
}
