package com.ai.prompt.service;

import com.ai.prompt.dto.CodeRequest;
import com.ai.prompt.dto.CodeResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Service
public class AIService {

    @Value("${api.key}")
    private String apiKey;

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    private static final int MAX_RETRIES = 2;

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

    // 🔹 External API call
    private String callLLM(String prompt) {
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
        );

        return webClient.post()
                .uri("/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey)
                .header("Content-Type", "application/json")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    // 🔹 Safe parsing
    private CodeResponse parseResponse(String responseJson) throws Exception {

        JsonNode jsonNode = objectMapper.readTree(responseJson);

        JsonNode textNode = jsonNode.path("candidates");

        if (!textNode.isArray() || textNode.isEmpty()) {
            throw new RuntimeException("Invalid response structure");
        }

        String explanation = textNode.get(0)
                .path("content")
                .path("parts")
                .get(0)
                .path("text")
                .asText();

        return new CodeResponse(explanation);
    }

    private CodeResponse fallbackResponse(String prompt) {
        return new CodeResponse("Unable to process request at the moment. Please try again later.");
    }

    private CodeResponse failureResponse(String message) {
        return new CodeResponse(message);
    }
}
