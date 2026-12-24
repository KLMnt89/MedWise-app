package com.healthos.healthos.service;

import com.healthos.healthos.config.ExaProperties;
import com.healthos.healthos.config.GeminiProperties;
import com.healthos.healthos.config.HttpClientConfig;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Both AI clients against a local server: what is sent, and what happens with every kind of answer. */
class GeminiServiceTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String answer = "";
    private volatile String path;
    private volatile String key;
    private volatile String sent;
    private GeminiService gemini;
    private ExaService exa;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            path = exchange.getRequestURI().getPath();
            key = exchange.getRequestHeaders().getFirst(path.endsWith("/answer") ? "x-api-key" : "x-goog-api-key");
            sent = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        AiBudget budget = mock(AiBudget.class);
        when(budget.spend()).thenReturn(true);
        HttpClientConfig http = new HttpClientConfig();
        gemini = new GeminiService(new GeminiProperties("test-key", "some-model", url), http.geminiRestClient(), mapper, budget);
        exa = new ExaService(new ExaProperties("exa-key", url), http.exaRestClient(), mapper, budget);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void geminiSays(String... parts) {
        answer = mapper.writeValueAsString(Map.of("candidates", java.util.List.of(Map.of("content",
                Map.of("parts", java.util.Arrays.stream(parts).map(text -> Map.of("text", text)).toList())))));
    }

    @Test
    void sendsThePhotoAndTheKeyTheWayTheApiExpects() {
        geminiSays("{\"name\":\"Аспирин µg\"}");
        assertThat(gemini.generateJson("Read this", new byte[]{1, 2, 3}, "image/png").orElseThrow().path("name").asText()).isEqualTo("Аспирин µg");
        assertThat(path).isEqualTo("/models/some-model:generateContent");
        assertThat(key).isEqualTo("test-key");
        JsonNode body = mapper.readTree(sent);
        assertThat(body.at("/contents/0/parts/0/text").asText()).contains("Never diagnose").contains("Read this");
        assertThat(body.at("/contents/0/parts/1/inline_data/mime_type").asText()).isEqualTo("image/png");
        assertThat(body.at("/contents/0/parts/1/inline_data/data").asText()).isEqualTo("AQID");
        assertThat(body.at("/generationConfig/responseMimeType").asText()).isEqualTo("application/json");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"a\":1}", "```json\n{\"a\":1}\n```", "```json {\"a\":1}```", "[{\"a\":1}]", "Here it is: {\"a\":1} Bye"})
    void findsTheObjectInEveryUsualWrapping(String text) {
        geminiSays(text);
        assertThat(gemini.generateJson("x", null, null).orElseThrow().path("a").asInt()).isEqualTo(1);
    }

    @Test
    void joinsPartsAndSkipsThoughts() {
        answer = "{\"candidates\":[{\"content\":{\"parts\":[{\"thought\":true,\"text\":\"hmm {\"},{\"text\":\"{\\\"a\\\":\"},{\"text\":\"1}\"}]}}]}";
        assertThat(gemini.generateJson("x", null, null).orElseThrow().path("a").asInt()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "42", "not json", "{\"candidates\":[]}", "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
            "{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}", "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"a\\\": 1, \"}]}}]}"})
    void anAnswerWithoutAnObjectIsNoAnswer(String body) {
        answer = body;
        assertThat(gemini.generateJson("x", null, null)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404, 429, 500, 503})
    void anErrorIsNoAnswer(int code) {
        status = code;
        answer = "{\"error\":{\"message\":\"no\"}}";
        assertThat(gemini.generateJson("x", null, null)).isEmpty();
        assertThat(exa.chatReply("x")).isEmpty();
        assertThat(exa.generateJson("x")).isEmpty();
    }

    @Test
    void exaChatNeverShowsRawJson() {
        answer = "{\"answer\":\"{\\\"reply\\\":\\\"Hello\\\"}\"}";
        assertThat(exa.chatReply("Hi")).isEqualTo("Hello");
        assertThat(path).isEqualTo("/answer");
        assertThat(key).isEqualTo("exa-key");
        assertThat(mapper.readTree(sent).path("query").asText()).contains("Hi");
        answer = "{\"answer\":\"Just text.\"}";
        assertThat(exa.chatReply("Hi")).isEqualTo("Just text.");
        for (String odd : new String[]{"{\\\"other\\\":1}", "{\\\"reply\\\": \\\"cut of", "[1,2]"}) {
            answer = "{\"answer\":\"" + odd + "\"}";
            assertThat(exa.chatReply("Hi")).as(odd).isEmpty();
        }
    }
}
