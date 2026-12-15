package app.folio.summary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import app.folio.config.AppProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The SDK brings its own HTTP client, so this serves it canned replies from localhost. */
class ClaudeClientTest {

    private HttpServer server;
    private int status = 200;
    private String reply;
    private String sent;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            sent = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ClaudeClient client(String key) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        return new ClaudeClient(new AppProperties(null, null, null, List.of(),
                new AppProperties.Claude(true, key, url, "claude-haiku-5-5", 12000, 300, 100, 500_000, 7,
                        new AppProperties.Triage(true, 600_000, 2))));
    }

    @Test
    void sendsThinkingOffWithoutSamplingSettingsAndReadsTextAndUsage() {
        reply = """
                {"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5",
                 "content":[{"type":"text","text":" Revenue rose. "}],"stop_reason":"end_turn","stop_sequence":null,
                 "usage":{"input_tokens":1200,"output_tokens":40}}
                """;

        ClaudeClient.Reply result = client("test-key").complete("system words", "user words");

        assertThat(result).isEqualTo(new ClaudeClient.Reply("Revenue rose.", 1200, 40, "claude-haiku-5-5",
                ClaudeClient.Stop.COMPLETE));
        JsonNode request = JsonMapper.shared().readTree(sent);
        assertThat(request.get("thinking").get("type").asString()).isEqualTo("disabled");
        assertThat(request.get("max_tokens").asInt()).isEqualTo(300);
        assertThat(request.has("temperature") || request.has("top_p") || request.has("top_k")).isFalse();
    }

    @Test
    void asksForJsonMatchingASchema() {
        reply = """
                {"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5",
                 "content":[{"type":"text","text":"{}"}],"stop_reason":"end_turn","stop_sequence":null,
                 "usage":{"input_tokens":10,"output_tokens":2}}
                """;

        client("test-key").completeJson("s", "u", 900, java.util.Map.of("type", "object"));

        JsonNode request = JsonMapper.shared().readTree(sent);
        assertThat(request.get("max_tokens").asInt()).isEqualTo(900);
        JsonNode format = request.get("output_config").get("format");
        assertThat(format.get("type").asString()).isEqualTo("json_schema");
        assertThat(format.get("schema").get("type").asString()).isEqualTo("object");
    }

    @Test
    void tellsRunningOutOfCreditApartFromOtherBadRequests() {
        status = 400;
        reply = """
                {"type":"error","error":{"type":"invalid_request_error",
                 "message":"Your credit balance is too low to access the Anthropic API."}}
                """;
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isInstanceOf(ClaudeClient.NoCreditException.class);

        reply = """
                {"type":"error","error":{"type":"invalid_request_error","message":"max_tokens: too large"}}
                """;
        assertThatThrownBy(() -> client("test-key").complete("s", "u"))
                .isNotInstanceOf(ClaudeClient.NoCreditException.class)
                .hasMessageContaining("max_tokens");
    }

    @Test
    void isNotConfiguredWithoutAKey() {
        assertThat(client("").configured()).isFalse();
    }
}
