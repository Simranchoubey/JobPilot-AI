package com.jobpilot.insights;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.jobpilot.insights.service.AiServiceUnavailableException;
import com.jobpilot.insights.service.JobPilotAiClient;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class JobPilotAiClientTest {

    @Test
    void forwardsInternalTokenAndReturnsAiJson() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://ai.test/skill-gaps/analyze"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-AI-Service-Token", "internal-token"))
                .andRespond(withSuccess("""
                        {"matched_skills":["Python"]}
                        """, MediaType.APPLICATION_JSON));
        JobPilotAiClient client = new JobPilotAiClient(builder, "http://ai.test", "internal-token");

        assertThat(client.post("/skill-gaps/analyze", Map.of()).path("matched_skills").get(0).asText())
                .isEqualTo("Python");
        server.verify();
    }

    @Test
    void reportsMissingInternalTokenAsServiceUnavailable() {
        JobPilotAiClient client = new JobPilotAiClient(
                RestClient.builder(), "http://ai.test", "");

        assertThatThrownBy(() -> client.post("/skill-gaps/analyze", Map.of()))
                .isInstanceOf(AiServiceUnavailableException.class)
                .hasMessageContaining("AI_SERVICE_TOKEN");
    }
}
