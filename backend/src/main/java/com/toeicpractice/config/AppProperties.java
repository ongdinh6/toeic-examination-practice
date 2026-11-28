package com.toeicpractice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String storageDir, Llm llm, Gemini gemini, Claude claude) {

    /** {@code provider}: gemini (default) or claude. */
    public record Llm(String provider) {
    }

    public record Gemini(String apiKey, String model) {
    }

    public record Claude(String apiKey, String model) {
    }
}
