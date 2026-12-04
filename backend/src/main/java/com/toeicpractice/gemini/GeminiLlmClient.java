package com.toeicpractice.gemini;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.types.Content;
import com.google.genai.types.FinishReason;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import com.google.genai.types.Part;
import com.google.genai.types.ThinkingConfig;
import com.google.genai.types.ThinkingLevel;
import com.toeicpractice.config.AppProperties;
import com.toeicpractice.llm.JsonSchemas;
import com.toeicpractice.llm.LlmClient;

/**
 * Google Gemini through the official Gen AI SDK. Works on the free tier of Google AI Studio;
 * free-tier rate limits are handled by waiting and retrying on HTTP 429.
 */
@Service
@ConditionalOnProperty(name = "app.llm.provider", havingValue = "gemini", matchIfMissing = true)
public class GeminiLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmClient.class);

    /** Inline request data is limited to about 20 MB; larger PDFs would need the Files API. */
    private static final int MAX_INLINE_BYTES = 19 * 1024 * 1024;
    /** Waits between retries on rate limits / overload, in seconds. */
    private static final int[] RETRY_DELAYS = {20, 40, 60, 120, 180};
    /** Retries on an overloaded model before moving on, as long as another model has quota left. */
    private static final int OVERLOAD_RETRIES = 2;

    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private volatile Client client;

    public GeminiLlmClient(AppProperties props) {
        this.props = props;
    }

    @Override
    public <T> Result<T> extract(String system, List<Input> inputs, String instruction, Class<T> type) {
        List<Part> parts = new ArrayList<>();
        for (Input in : inputs) {
            if (in.bytes().length > MAX_INLINE_BYTES) {
                throw new IllegalStateException("File gửi cho Gemini quá lớn (" + in.bytes().length / 1024 / 1024
                        + " MB, tối đa ~19 MB). Hãy chia đề thành khoảng trang nhỏ hơn.");
            }
            parts.add(Part.fromBytes(in.bytes(), in.mimeType()));
        }
        parts.add(Part.fromText(instruction));

        GenerateContentConfig config = GenerateContentConfig.builder()
                .systemInstruction(Content.fromParts(Part.fromText(system)))
                .responseMimeType("application/json")
                .responseJsonSchema(JsonSchemas.of(type))
                .maxOutputTokens(65536)
                .temperature(0f)
                // Copying text needs little reasoning; at the default level Part 6 alone used 57k tokens.
                .thinkingConfig(ThinkingConfig.builder().thinkingLevel(ThinkingLevel.Known.LOW))
                .build();

        GenerateContentResponse response = call(List.of(Content.builder().role("user").parts(parts).build()), config);
        String json = response.text();
        if (json == null || json.isBlank()) {
            throw new IllegalStateException("Gemini không trả về nội dung (finishReason=" + finishReason(response) + ")");
        }
        try {
            return new Result<>(mapper.readValue(json, type), usage(response));
        } catch (Exception e) {
            throw new IllegalStateException("Không đọc được JSON trả về từ Gemini: " + e.getMessage(), e);
        }
    }

    /**
     * Tries the configured models in order. The free tier allows a fixed number of requests per day
     * <em>per model</em>, so a model whose daily quota is used up is skipped until the quota resets
     * (midnight Pacific time) and the next model takes over. Per-minute limits and overload are retried; a model
     * that stays overloaded is left for the next one, because every failed attempt also counts against its quota.
     */
    private GenerateContentResponse call(List<Content> contents, GenerateContentConfig config) {
        ApiException lastDailyLimit = null;
        List<String> usable = models().stream().filter(m -> !exhaustedToday(m)).toList();
        for (String model : usable) {
            boolean lastModel = model.equals(usable.get(usable.size() - 1));
            for (int attempt = 0; ; attempt++) {
                try {
                    GenerateContentResponse response = client().models.generateContent(model, contents, config);
                    checkFinish(response);
                    log.info("Gemini {} finish={} usage={}", model, finishReason(response), usage(response));
                    return response;
                } catch (ApiException e) {
                    if (e.code() == 429 && isDailyLimit(e)) {
                        log.warn("Gemini {} daily free quota used up, switching model", model);
                        exhausted.put(model, quotaDay());
                        lastDailyLimit = e;
                        break;
                    }
                    boolean retryable = e.code() == 429 || e.code() == 500 || e.code() == 503 || e.code() == 504;
                    if (retryable && e.code() != 429 && attempt >= OVERLOAD_RETRIES && !lastModel) {
                        log.warn("Gemini {} still overloaded, switching model", model);
                        break;
                    }
                    if (!retryable || attempt >= RETRY_DELAYS.length) {
                        throw new IllegalStateException(describe(e, model), e);
                    }
                    log.warn("Gemini {} {} ({}), retrying in {}s", model, e.code(), e.status(), RETRY_DELAYS[attempt]);
                    sleep(RETRY_DELAYS[attempt]);
                }
            }
        }
        throw new IllegalStateException("Tất cả model Gemini (" + String.join(", ", models())
                + ") đã hết hạn mức miễn phí hôm nay. Hạn mức đặt lại lúc 0h giờ Thái Bình Dương (~14-15h giờ Việt Nam); "
                + "sau đó bấm 'Chạy lại'.", lastDailyLimit);
    }

    /** Models whose daily free quota ran out, with the (Pacific) day it happened. */
    private final Map<String, LocalDate> exhausted = new ConcurrentHashMap<>();

    private List<String> models() {
        return Arrays.stream(props.gemini().model().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private boolean exhaustedToday(String model) {
        return quotaDay().equals(exhausted.get(model));
    }

    private static LocalDate quotaDay() {
        return LocalDate.now(ZoneId.of("America/Los_Angeles"));
    }

    private static boolean isDailyLimit(ApiException e) {
        String m = String.valueOf(e.getMessage()) + " " + String.valueOf(e.message());
        return m.contains("PerDay") || m.contains("per day");
    }

    private static void checkFinish(GenerateContentResponse response) {
        FinishReason.Known reason = Optional.ofNullable(finishReason(response))
                .map(FinishReason::knownEnum).orElse(FinishReason.Known.STOP);
        switch (reason) {
            case STOP, FINISH_REASON_UNSPECIFIED -> {
            }
            case MAX_TOKENS -> throw new IllegalStateException("Kết quả quá dài, bị cắt ở giới hạn token đầu ra");
            case RECITATION -> throw new IllegalStateException(
                    "Gemini dừng vì cơ chế chống chép nguyên văn nội dung có bản quyền (RECITATION). "
                            + "Thử chạy lại, hoặc chia đề thành khoảng trang nhỏ hơn.");
            default -> throw new IllegalStateException("Gemini dừng bất thường: " + reason);
        }
    }

    private static FinishReason finishReason(GenerateContentResponse response) {
        try {
            return response.finishReason();
        } catch (RuntimeException e) {
            return null; // no candidates (e.g. the prompt itself was blocked)
        }
    }

    private static Usage usage(GenerateContentResponse response) {
        return response.usageMetadata().map(u -> new Usage(
                u.promptTokenCount().orElse(0),
                u.candidatesTokenCount().orElse(0) + u.thoughtsTokenCount().orElse(0),
                u.cachedContentTokenCount().orElse(0),
                0)).orElse(Usage.ZERO);
    }

    private static String describe(ApiException e, String model) {
        return switch (e.code()) {
            case 400 -> "Gemini từ chối yêu cầu (400): " + e.message();
            case 401, 403 -> "GEMINI_API_KEY không hợp lệ hoặc không có quyền (" + e.code() + ")";
            case 404 -> "Không tìm thấy model '" + model + "'. Kiểm tra GEMINI_MODEL.";
            case 429 -> "Đã hết hạn mức miễn phí của Gemini (429). Đợi một lúc hoặc sang ngày mai rồi bấm 'Chạy lại'.";
            default -> "Lỗi Gemini " + e.code() + ": " + e.message();
        };
    }

    private static void sleep(int seconds) {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Bị dừng khi đang chờ Gemini", ie);
        }
    }

    private Client client() {
        Client c = client;
        if (c == null) {
            synchronized (this) {
                if (client == null) {
                    String key = props.gemini().apiKey();
                    if (key == null || key.isBlank()) {
                        throw new IllegalStateException("Chưa cấu hình GEMINI_API_KEY (lấy miễn phí tại "
                                + "https://aistudio.google.com/apikey), đặt vào application-local.properties rồi khởi động lại.");
                    }
                    client = Client.builder()
                            .apiKey(key)
                            .httpOptions(HttpOptions.builder()
                                    .timeout(10 * 60 * 1000)
                                    // The SDK silently sends a failed request 5 times by default, each one counted
                                    // against the daily quota; call() does the retrying.
                                    .retryOptions(HttpRetryOptions.builder().attempts(1))
                                    .build())
                            .build();
                }
                c = client;
            }
        }
        return c;
    }
}
