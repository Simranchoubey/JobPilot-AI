package com.jobpilot.insights.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class JobPilotAiClient {

    private static final Logger log = Logger.getLogger(JobPilotAiClient.class.getName());
    private final RestClient restClient;
    private final String serviceToken;

    public JobPilotAiClient(
            RestClient.Builder builder,
            @Value("${jobpilot.ai-service.url}") String serviceUrl,
            @Value("${jobpilot.ai-service.token:}") String serviceToken) {
        this.restClient = builder.baseUrl(serviceUrl).build();
        this.serviceToken = serviceToken;
    }

    public JsonNode post(String path, Object requestBody) {
        if (serviceToken.isBlank()) {
            throw new AiServiceUnavailableException("AI_SERVICE_TOKEN is not configured.");
        }
        try {
            JsonNode response = restClient.post()
                    .uri(path)
                    .header("X-AI-Service-Token", serviceToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null) {
                throw new AiServiceUnavailableException("The AI service returned an empty response.");
            }
            return response;
        } catch (RestClientException exception) {
            log.log(Level.WARNING, "AI service request failed for " + path, exception);
            throw new AiServiceUnavailableException("The AI service could not complete this analysis.");
        }
    }
}
