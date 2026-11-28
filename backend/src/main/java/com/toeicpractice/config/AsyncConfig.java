package com.toeicpractice.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AsyncConfig {

    /**
     * Import jobs run one at a time: each one sends large PDFs to the Claude API,
     * and running them serially keeps us well inside rate limits.
     */
    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService importExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "import-worker");
            t.setDaemon(true);
            return t;
        });
    }
}
