package com.ai.prompt.dto;

import lombok.Data;

@Data
public class EmailRequest {
    private String recipient;
    private String subject;
    private String context;
    private String tone; // e.g., "professional", "casual", "formal"
    private double temperature = 0.7; // Default temperature
    private String model = "gemini-1.5-flash"; // Default model
}
