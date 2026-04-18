package com.ai.prompt;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class AiPromptApplication {

	public static void main(String[] args) {
		SpringApplication.run(AiPromptApplication.class, args);
	}

    @Bean
    public ObjectMapper objectMapper(){
        return new ObjectMapper();
    }
}
