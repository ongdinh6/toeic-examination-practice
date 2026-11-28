package com.toeicpractice.llm;

import java.util.List;

/**
 * The model that reads PDF pages and writes explanations. Implemented by Gemini (default, free tier)
 * and Claude; pick one with {@code app.llm.provider}.
 */
public interface LlmClient {

    /** A PDF or image to show the model. */
    record Input(byte[] bytes, String mimeType) {
        public static Input pdf(byte[] bytes) {
            return new Input(bytes, "application/pdf");
        }
    }

    record Usage(long inputTokens, long outputTokens, long cacheReadTokens, long cacheWriteTokens) {
        public static final Usage ZERO = new Usage(0, 0, 0, 0);

        public Usage plus(Usage o) {
            return new Usage(inputTokens + o.inputTokens, outputTokens + o.outputTokens,
                    cacheReadTokens + o.cacheReadTokens, cacheWriteTokens + o.cacheWriteTokens);
        }
    }

    record Result<T>(T value, Usage usage) {
    }

    /**
     * Shows the model {@code inputs} followed by {@code instruction} and parses its JSON reply into
     * {@code type}. Keep {@code system} and {@code inputs} identical across calls about the same
     * document so providers can reuse their prompt cache.
     */
    <T> Result<T> extract(String system, List<Input> inputs, String instruction, Class<T> type);

    /** A plain-text (Markdown) reply. */
    Result<String> ask(String system, String prompt);
}
