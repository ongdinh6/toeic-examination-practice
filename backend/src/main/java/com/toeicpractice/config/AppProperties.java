package com.toeicpractice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String storageDir, Llm llm, Gemini gemini, Claude claude, Admin admin) {

    /** The single account allowed into the library (import, edit, publish). */
    public record Admin(String username, String password) {
    }

    /** {@code provider}: gemini (default) or claude. */
    public record Llm(String provider) {
    }

    public record Gemini(String apiKey, String model) {
    }

    public record Claude(String apiKey, String model) {
    }
}
