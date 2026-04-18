package com.ai.prompt.controller;

import com.ai.prompt.dto.*;
import com.ai.prompt.service.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AIController {

    private final AIService aiService;
    private final LogAnalysisService logAnalysisService;
    private final EmailGenerationService emailGenerationService;
    private final CacheService cacheService;

    public AIController(AIService aiService, LogAnalysisService logAnalysisService,
                       EmailGenerationService emailGenerationService, CacheService cacheService) {
        this.aiService = aiService;
        this.logAnalysisService = logAnalysisService;
        this.emailGenerationService = emailGenerationService;
        this.cacheService = cacheService;
    }

    @PostMapping("/explain-code")
    public ResponseEntity<CodeResponse> explainCode(@RequestBody CodeRequest request) {
        CodeResponse response = aiService.explainCode(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/analyze-log")
    public ResponseEntity<LogResponse> analyzeLog(@RequestBody LogRequest request) {
        LogResponse response = logAnalysisService.analyzeLog(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Generates a professional email using AI with caching.
     * Rate limited and cached for performance.
     */
    @PostMapping("/generate-email")
    public ResponseEntity<EmailResponse> generateEmail(@RequestBody EmailRequest request) {
        EmailResponse response = emailGenerationService.generateEmail(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Bonus: Manually invalidate cache (admin endpoint)
     */
    @DeleteMapping("/cache/{cacheKey}")
    public ResponseEntity<String> invalidateCache(@PathVariable String cacheKey) {
        cacheService.invalidateCache(cacheKey);
        return ResponseEntity.ok("Cache invalidated for key: " + cacheKey);
    }
}
