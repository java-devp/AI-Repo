package com.ai.prompt.service;

import com.ai.prompt.dto.EmailRequest;
import com.ai.prompt.dto.EmailResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailGenerationService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final CacheService cacheService;

    @Value("${api.key}")
    private String apiKey;

    @Autowired
    public EmailGenerationService(WebClient.Builder webClientBuilder, ObjectMapper objectMapper, CacheService cacheService) {
        this.webClient = webClientBuilder.baseUrl("https://generativelanguage.googleapis.com").build();
        this.objectMapper = objectMapper;
        this.cacheService = cacheService;
    }

    /**
     * Generates an email using LLM with caching.
     */
    public EmailResponse generateEmail(EmailRequest request) {
        long startTime = System.currentTimeMillis();

        // Generate cache key
        String cacheKey = cacheService.generateCacheKey(
            buildPrompt(request),
            request.getModel(),
            request.getTemperature()
        );

        // Check cache first
        String cachedResponse = cacheService.getCachedResponse(cacheKey);
        if (cachedResponse != null) {
            EmailResponse response = new EmailResponse();
            response.setGeneratedEmail(cachedResponse);
            response.setCacheKey(cacheKey);
            response.setFromCache(true);
            response.setProcessingTimeMs(System.currentTimeMillis() - startTime);
            return response;
        }

        // Cache miss - call LLM
        String generatedEmail = callLLM(buildPrompt(request), request.getModel());
        cacheService.cacheResponse(cacheKey, generatedEmail, request.getTemperature());

        EmailResponse response = new EmailResponse();
        response.setGeneratedEmail(generatedEmail);
        response.setCacheKey(cacheKey);
        response.setFromCache(false);
        response.setProcessingTimeMs(System.currentTimeMillis() - startTime);

        return response;
    }

    /**
     * Builds the prompt for email generation.
     */
    private String buildPrompt(EmailRequest request) {
        return String.format(
            "You are a professional email writer. Generate a %s email to %s with subject '%s'. " +
            "Context: %s. Make it concise and appropriate for the recipient.",
            request.getTone(),
            request.getRecipient(),
            request.getSubject(),
            request.getContext()
        );
    }

    /**
     * Calls the Gemini LLM API.
     */
    private String callLLM(String prompt, String model) {
        Map<String, Object> requestBody = Map.of(
            "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
        );

        String responseJson = webClient.post()
            .uri("/v1beta/models/" + model + ":generateContent?key=" + apiKey)
            .header("Content-Type", "application/json")
            .bodyValue(requestBody)
            .retrieve()
            .bodyToMono(String.class)
            .block();

        try {
            JsonNode jsonNode = objectMapper.readTree(responseJson);
            return jsonNode.path("candidates").get(0)
                .path("content").path("parts").get(0)
                .path("text").asText();
        } catch (Exception e) {
            log.error("Error parsing LLM response", e);
            throw new RuntimeException("Failed to generate email", e);
        }
    }
}
