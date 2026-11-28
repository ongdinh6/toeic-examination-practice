package com.toeicpractice.claude;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.toeicpractice.config.AppProperties;
import com.toeicpractice.llm.LlmClient;

/** Claude through the Anthropic Java SDK. Enable with {@code app.llm.provider=claude}. */
@Service
@ConditionalOnProperty(name = "app.llm.provider", havingValue = "claude")
public class ClaudeLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeLlmClient.class);

    /** Refusal fallback: if the model declines, the API retries on a fallback model it picks. */
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private volatile AnthropicClient client;

    public ClaudeLlmClient(AppProperties props) {
        this.props = props;
    }

    /** Inputs are marked for prompt caching, so several calls about the same pages pay full price once. */
    private static ContentBlockParam block(Input in) {
        String data = Base64.getEncoder().encodeToString(in.bytes());
        if ("application/pdf".equals(in.mimeType())) {
            return ContentBlockParam.ofDocument(DocumentBlockParam.builder()
                    .source(Base64PdfSource.builder().data(data).build())
                    .cacheControl(CacheControlEphemeral.builder().build())
                    .build());
        }
        return ContentBlockParam.ofImage(ImageBlockParam.builder()
                .source(Base64ImageSource.builder().data(data)
                        .mediaType(Base64ImageSource.MediaType.of(in.mimeType())).build())
                .cacheControl(CacheControlEphemeral.builder().build())
                .build());
    }

    private static ContentBlockParam text(String text) {
        return ContentBlockParam.ofText(TextBlockParam.builder().text(text).build());
    }

    /** Structured outputs over a streamed response, because extracting a whole part can produce a long reply. */
    @Override
    public <T> Result<T> extract(String system, List<Input> inputs, String instruction, Class<T> type) {
        List<ContentBlockParam> content = new ArrayList<>();
        inputs.forEach(in -> content.add(block(in)));
        content.add(text(instruction));

        StructuredMessageCreateParams<T> params = MessageCreateParams.builder()
                .model(props.claude().model())
                .maxTokens(64000L)
                .system(system)
                .addUserMessageOfContentBlockParams(content)
                .outputConfig(type)
                .putAdditionalHeader("anthropic-beta", FALLBACK_BETA)
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .build();

        StringBuilder out = new StringBuilder();
        StopReason stopReason = null;
        long input = 0, output = 0, cacheRead = 0, cacheWrite = 0;
        try (StreamResponse<RawMessageStreamEvent> stream = client().messages().createStreaming(params)) {
            for (RawMessageStreamEvent event : (Iterable<RawMessageStreamEvent>) stream.stream()::iterator) {
                if (event.messageStart().isPresent()) {
                    var u = event.messageStart().get().message().usage();
                    input = u.inputTokens();
                    cacheRead = u.cacheReadInputTokens().orElse(0L);
                    cacheWrite = u.cacheCreationInputTokens().orElse(0L);
                }
                event.contentBlockDelta().flatMap(d -> d.delta().text()).ifPresent(t -> out.append(t.text()));
                if (event.messageDelta().isPresent()) {
                    var delta = event.messageDelta().get();
                    stopReason = delta.delta().stopReason().orElse(stopReason);
                    output = delta.usage().outputTokens();
                }
            }
        }
        Usage usage = new Usage(input, output, cacheRead, cacheWrite);
        log.info("Claude extract {} stop={} usage={}", type.getSimpleName(), stopReason, usage);

        if (StopReason.REFUSAL.equals(stopReason)) {
            throw new IllegalStateException("Claude từ chối xử lý yêu cầu này (refusal)");
        }
        if (StopReason.MAX_TOKENS.equals(stopReason)) {
            throw new IllegalStateException("Kết quả quá dài, bị cắt ở giới hạn max_tokens");
        }
        try {
            return new Result<>(mapper.readValue(out.toString(), type), usage);
        } catch (Exception e) {
            throw new IllegalStateException("Không đọc được JSON trả về từ Claude: " + e.getMessage(), e);
        }
    }

    @Override
    public Result<String> ask(String system, String prompt) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(props.claude().model())
                .maxTokens(16000L)
                .system(system)
                .addUserMessage(prompt)
                .putAdditionalHeader("anthropic-beta", FALLBACK_BETA)
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .build();
        Message response = client().messages().create(params);
        if (response.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
            throw new IllegalStateException("Claude từ chối xử lý yêu cầu này (refusal)");
        }
        StringBuilder text = new StringBuilder();
        response.content().forEach(block -> block.text().ifPresent(t -> text.append(t.text())));
        var u = response.usage();
        return new Result<>(text.toString().trim(), new Usage(u.inputTokens(), u.outputTokens(),
                u.cacheReadInputTokens().orElse(0L), u.cacheCreationInputTokens().orElse(0L)));
    }

    private AnthropicClient client() {
        AnthropicClient c = client;
        if (c == null) {
            synchronized (this) {
                if (client == null) {
                    String key = props.claude().apiKey();
                    if (key == null || key.isBlank()) {
                        throw new IllegalStateException(
                                "Chưa cấu hình ANTHROPIC_API_KEY. Đặt biến môi trường rồi khởi động lại backend.");
                    }
                    client = AnthropicOkHttpClient.builder().apiKey(key).build();
                }
                c = client;
            }
        }
        return c;
    }
}
