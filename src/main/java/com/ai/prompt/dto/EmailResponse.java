package com.ai.prompt.dto;

import lombok.Data;

@Data
public class EmailResponse {
    private String generatedEmail;
    private String cacheKey; // For debugging/logging
    private boolean fromCache; // Indicates if response came from cache
    private long processingTimeMs; // Time taken to generate/process
}
