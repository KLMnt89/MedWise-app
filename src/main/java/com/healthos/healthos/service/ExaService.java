package com.healthos.healthos.service;

import com.healthos.healthos.config.ExaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class ExaService {

    private static final Logger log = LoggerFactory.getLogger(ExaService.class);
    private static final String SAFETY = """
            You are HealthOS, an information and safety-support tool. You are not a doctor.
            Never diagnose. Never invent a dose or treatment instruction.
            Never tell the user to stop a prescribed medication.
            Never claim a medicine or water sample is definitely safe for a specific person.
            Use cautious, general language. Public web sources are unverified background, not clinical evidence.
            """;

    private final ExaProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final AiBudget budget;

    public ExaService(ExaProperties properties, RestClient exaRestClient, ObjectMapper objectMapper, AiBudget budget) {
        this.properties = properties;
        this.restClient = exaRestClient;
        this.objectMapper = objectMapper;
        this.budget = budget;
    }

    /**
     * Chat reply from Exa: JSON.reply if present, otherwise the answer when it is plain text.
     */
    public String chatReply(String prompt) {
        String raw = answer(prompt);
        if (raw == null || raw.isBlank()) {
            return "";
        }
        Optional<JsonNode> parsed = parseJsonFromAnswer(objectMapper, raw);
        if (parsed.isPresent()) {
            String reply = parsed.get().path("reply").asText("");
            return reply; // blank when it answered something else; never show raw JSON
        }
        return raw.trim().startsWith("{") || raw.trim().startsWith("[") || raw.trim().startsWith("```") ? "" : raw;
    }

    /**
     * Structured JSON for scans. Empty if the key is missing or Exa fails.
     */
    public Optional<JsonNode> generateJson(String prompt) {
        String answer = answer(prompt);
        if (answer == null || answer.isBlank()) {
            return Optional.empty();
        }
        return parseJsonFromAnswer(objectMapper, answer);
    }

    public String answer(String prompt) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            log.info("Exa skipped: API key is not configured");
            return "";
        }
        if (prompt == null || prompt.isBlank()) {
            return "";
        }
        if (!budget.spend()) {
            log.warn("Exa skipped: daily AI limit reached");
            return "";
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("query", SAFETY + "\n" + prompt.trim() + "\nReply with JSON only. No markdown.");

            String raw = restClient.post()
                    .uri(properties.baseUrl() + "/answer")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-api-key", properties.apiKey())
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .body(body)
                    .retrieve()
                    .body(String.class);
            if (raw == null || raw.isBlank()) {
                return "";
            }
            JsonNode root = objectMapper.readTree(raw);
            return root.path("answer").asText("");
        } catch (Exception ex) {
            log.warn("Exa answer failed: {}", ex.getMessage());
            return "";
        }
    }

    /** The JSON object in an answer. Models sometimes wrap it in a list, in markdown or in a sentence. */
    static Optional<JsonNode> parseJsonFromAnswer(ObjectMapper mapper, String answer) {
        String trimmed = stripFences(answer);
        return object(mapper, trimmed).or(() -> {
            int start = trimmed.indexOf('{');
            int end = trimmed.lastIndexOf('}');
            return start >= 0 && end > start ? object(mapper, trimmed.substring(start, end + 1)) : Optional.empty();
        });
    }

    private static Optional<JsonNode> object(ObjectMapper mapper, String text) {
        try {
            JsonNode node = mapper.readTree(text);
            JsonNode found = node.isArray() && node.size() == 1 ? node.get(0) : node;
            return found.isObject() ? Optional.of(found) : Optional.empty();
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    static String stripFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNl = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                return trimmed.substring(firstNl + 1, lastFence).trim();
            }
        }
        return trimmed;
    }
}
