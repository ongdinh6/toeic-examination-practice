package com.toeicpractice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String storageDir, Llm llm, Gemini gemini, Claude claude, Admin admin, Learner learner, Auth auth) {

    /** {@code secureCookie}: mark the session cookie Secure (HTTPS deployments such as Render). */
    public record Auth(boolean secureCookie) {
    }

    /** The single account allowed into the library (import, edit, publish). */
    public record Admin(String username, String password) {
    }

    /** The shared practice account: only someone logged in (as this or the admin) can see the tests. */
    public record Learner(String username, String password) {
    }

    /** {@code provider}: gemini (default) or claude. */
    public record Llm(String provider) {
    }

    public record Gemini(String apiKey, String model) {
    }

    public record Claude(String apiKey, String model) {
    }
}
