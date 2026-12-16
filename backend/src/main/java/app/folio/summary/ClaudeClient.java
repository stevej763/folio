package app.folio.summary;

import java.time.Duration;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.BadRequestException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.ThinkingConfigDisabled;

import app.folio.config.AppProperties;

/**
 * The Claude Messages API, through the official SDK (nothing else touches it). It never logs the key or
 * the text it sends.
 */
@Component
public class ClaudeClient {

    private final AppProperties.Claude config;
    private final AnthropicClient client;

    public ClaudeClient(AppProperties props) {
        this.config = props.claude();
        this.client = config.configured()
                ? AnthropicOkHttpClient.builder().apiKey(config.apiKey()).baseUrl(config.baseUrl())
                        .timeout(Duration.ofSeconds(60)).build()
                : null;
    }

    public enum Stop {
        COMPLETE,
        MAX_TOKENS,
        REFUSAL
    }

    public record Reply(String text, long inputTokens, long outputTokens, String model, Stop stop) {
    }

    /** The account is out of credit: nothing will work until someone tops it up. */
    public static class NoCreditException extends RuntimeException {

        public NoCreditException(Throwable cause) {
            super("The Claude API account is out of credit", cause);
        }
    }

    public boolean configured() {
        return client != null;
    }

    /** One system prompt and one user message, with thinking off. */
    public Reply complete(String system, String user) {
        return complete(system, user, config.maxOutputTokens());
    }

    /** As {@link #complete(String, String)}, with its own limit on the reply. */
    public Reply complete(String system, String user, int maxTokens) {
        return send(params(system, user, maxTokens).build());
    }

    /** As {@link #complete}, but the reply is JSON that matches {@code schema} (a JSON schema object). */
    public Reply completeJson(String system, String user, int maxTokens, Map<String, Object> schema) {
        JsonOutputFormat.Schema.Builder format = JsonOutputFormat.Schema.builder();
        schema.forEach((key, value) -> format.putAdditionalProperty(key, JsonValue.from(value)));
        return send(params(system, user, maxTokens)
                .outputConfig(OutputConfig.builder()
                        .format(JsonOutputFormat.builder().schema(format.build()).build())
                        .build())
                .build());
    }

    private MessageCreateParams.Builder params(String system, String user, int maxTokens) {
        return MessageCreateParams.builder()
                .model(config.model())
                .maxTokens(maxTokens)
                .system(system)
                .addUserMessage(user)
                .thinking(ThinkingConfigDisabled.builder().build());
    }

    private Reply send(MessageCreateParams params) {
        if (client == null) {
            throw new IllegalStateException("No Claude API key is set");
        }
        Message message;
        try {
            message = client.messages().create(params);
        } catch (BadRequestException e) {
            // Running out of credit is an ordinary invalid_request_error; only the message tells it apart.
            if (String.valueOf(e.getMessage()).contains("credit balance is too low")) {
                throw new NoCreditException(e);
            }
            throw e;
        }
        StringBuilder text = new StringBuilder();
        message.content().forEach(block -> block.text().ifPresent(t -> text.append(t.text())));
        Stop stop = message.stopReason().map(reason -> {
            if (StopReason.REFUSAL.equals(reason)) {
                return Stop.REFUSAL;
            }
            return StopReason.MAX_TOKENS.equals(reason) ? Stop.MAX_TOKENS : Stop.COMPLETE;
        }).orElse(Stop.COMPLETE);
        return new Reply(text.toString().strip(), message.usage().inputTokens(), message.usage().outputTokens(),
                config.model(), stop);
    }
}
