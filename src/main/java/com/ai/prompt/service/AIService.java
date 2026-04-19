package com.ai.prompt.service;

import com.ai.prompt.dto.CodeRequest;
import com.ai.prompt.dto.CodeResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class AIService {

    @Value("${api.key}")
    private String apiKey;

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    private static final int MAX_RETRIES = 2;
    private static final String MODEL = "gemini-2.5-pro";

    @Autowired
    public AIService(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder.baseUrl("https://generativelanguage.googleapis.com").build();
        this.objectMapper = objectMapper;
    }

    public CodeResponse explainCode(CodeRequest request) {

        // ✅ Guardrail 1: Input validation
        if (request == null || request.getUserCode() == null || request.getUserCode().trim().isEmpty()) {
            return failureResponse("Code input cannot be empty");
        }

        String prompt = request.getUserCode().trim();

        // ✅ Guardrail 2: Input size limit
        if (prompt.length() > 1000) {
            return failureResponse("Input too large (max 1000 characters)");
        }

        int attempt = 0;

        while (attempt <= MAX_RETRIES) {
            try {
                String responseJson = callLLM(prompt);

                CodeResponse response = parseResponse(responseJson);

                // ✅ Guardrail 3: Output validation
                if (response == null || response.getExplanation() == null || response.getExplanation().isEmpty()) {
                    throw new RuntimeException("Invalid AI response");
                }

                return response;

            } catch (Exception e) {
                attempt++;

                // 🔁 Retry logic
                if (attempt > MAX_RETRIES) {
                    return fallbackResponse(prompt);
                }
            }
        }

        return fallbackResponse(prompt);
    }

    /**
     * Calls the Gemini LLM API with proper URL construction and error handling.
     * URL Format: https://generativelanguage.googleapis.com/v1/models/gemini-1.5-pro:generateContent?key={key}
     */
    private String callLLM(String prompt) {
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
        );

        log.debug("Calling Gemini API with model: {}", MODEL);

        try {
            // Build complete URL: /v1/models/gemini-1.5-pro:generateContent?key=xxx
            String uri = "/v1/models/gemini-2.5-pro:generateContent?key=" + apiKey;
            log.debug("Calling API endpoint: {}", uri.replaceAll("key=.*", "key=***"));

            String responseJson = webClient.post()
                    .uri(uri)
                    .header("Content-Type", "application/json")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            if (responseJson == null) {
                log.error("API returned null response");
                throw new RuntimeException("Empty response from API");
            }

            log.debug("API Response received, length: {}", responseJson.length());
            return responseJson;

        } catch (WebClientResponseException e) {
            log.error("WebClient Exception - Status: {}, Body: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error calling API: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to call API: " + e.getMessage(), e);
        }
    }

    /**
     * Parses API response with error handling.
     */
    private CodeResponse parseResponse(String responseJson) throws Exception {

        JsonNode jsonNode = objectMapper.readTree(responseJson);

        // Check for API errors in response
        if (jsonNode.has("error")) {
            JsonNode error = jsonNode.get("error");
            log.error("API returned error: {}", error);
            throw new RuntimeException("API Error: " + error.toString());
        }

        JsonNode textNode = jsonNode.path("candidates");

        if (!textNode.isArray() || textNode.isEmpty()) {
            log.error("Invalid response structure from API");
            throw new RuntimeException("Invalid response structure");
        }

        String explanation = textNode.get(0)
                .path("content")
                .path("parts")
                .get(0)
                .path("text")
                .asText();

        if (explanation.isEmpty()) {
            log.error("Empty explanation from API");
            throw new RuntimeException("Empty explanation from API");
        }

        log.info("Successfully parsed API response, explanation length: {}", explanation.length());
        return new CodeResponse(explanation);
    }

    private CodeResponse fallbackResponse(String prompt) {
        log.warn("Returning fallback response");
        return new CodeResponse("Unable to process request at the moment. Please try again later.");
    }

    private CodeResponse failureResponse(String message) {
        log.warn("Returning failure response: {}", message);
        return new CodeResponse(message);
    }
}
