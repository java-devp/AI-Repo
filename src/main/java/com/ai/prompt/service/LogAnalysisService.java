package com.ai.prompt.service;

import com.ai.prompt.dto.LogRequest;
import com.ai.prompt.dto.LogResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Service
public class LogAnalysisService {
    @Value("${api.key}")
    private String apiKey;

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    private static final int MAX_RETRIES = 2;

    @Autowired
    public LogAnalysisService(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder.baseUrl("https://generativelanguage.googleapis.com").build();
        this.objectMapper = objectMapper;
    }

    public LogResponse analyzeLog(LogRequest request) {

        //  Guardrail 1: Input validation
        if (request == null || request.getLogContent() == null || request.getLogContent().trim().isEmpty()) {
            return failure("Log cannot be empty");
        }

        String log = request.getLogContent().trim();

        // ✅ Guardrail 2: Size limit
        if (log.length() > 2000) {
            return failure("Log too large (max 2000 chars)");
        }

        //  Better Prompt (JSON structured response)
        String prompt = """
        You are a senior Java architect and DevOps expert.

        Analyze the following log and return ONLY valid JSON in this format:
        {
          "summary": "Brief summary",
          "rootCause": "Cause of issue",
          "suggestion": "Fix or prevention",
          "status": "ERROR/WARNING/INFO"
        }

        Do not add extra text. Only return JSON.

        Log:
        """ + log;

        int attempt = 0;

        while (attempt <= MAX_RETRIES) {
            try {
                String responseJson = callLLM(prompt);

                String aiText = extractText(responseJson);

                // ✅ Guardrail 3: Validate AI output
                if (aiText == null || aiText.isEmpty()) {
                    throw new RuntimeException("Empty AI response");
                }

                return parseJsonResponse(aiText);

            } catch (Exception e) {
                attempt++;
                System.out.println("Retry attempt: " + attempt + " due to: " + e.getMessage());

                // 🔁 Backoff
                try {
                    Thread.sleep(1000 * attempt);
                } catch (InterruptedException ignored) {}

                if (attempt > MAX_RETRIES) {
                    return fallback();
                }
            }
        }

        return fallback();
    }

    //  Call LLM API
    private String callLLM(String prompt) {

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
        );

        return webClient.post()
                .uri("/v1beta/models/gemini-1.5-flash:generateContent?key=" + apiKey)
                .header("Content-Type", "application/json")
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    //  Extract text safely
    private String extractText(String responseJson) throws Exception {

        JsonNode jsonNode = objectMapper.readTree(responseJson);

        JsonNode candidates = jsonNode.path("candidates");

        if (!candidates.isArray() || candidates.isEmpty()) {
            throw new RuntimeException("Invalid response structure");
        }

        return candidates.get(0)
                .path("content")
                .path("parts")
                .get(0)
                .path("text")
                .asText();
    }

    //  Parse JSON response from AI (NO string parsing)
    private LogResponse parseJsonResponse(String aiText) throws Exception {

        JsonNode jsonNode = objectMapper.readTree(aiText);

        LogResponse res = new LogResponse();

        res.setSummary(jsonNode.path("summary").asText("Not available"));
        res.setRootCause(jsonNode.path("rootCause").asText("Not available"));
        res.setSuggestion(jsonNode.path("suggestion").asText("Not available"));
        res.setStatus(jsonNode.path("status").asText("UNKNOWN"));

        return res;
    }

    private LogResponse fallback() {
        LogResponse res = new LogResponse();
        res.setSummary("Unable to analyze log");
        res.setRootCause("Unknown");
        res.setSuggestion("Please check logs manually");
        res.setStatus("FAILED");
        return res;
    }

    private LogResponse failure(String message) {
        LogResponse res = new LogResponse();
        res.setSummary(message);
        res.setRootCause("Invalid Input");
        res.setSuggestion("Fix input and try again");
        res.setStatus("FAILED");
        return res;
    }
}
