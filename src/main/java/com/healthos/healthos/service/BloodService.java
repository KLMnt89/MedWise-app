package com.healthos.healthos.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.healthos.healthos.config.HealthosProperties;
import com.healthos.healthos.dto.BloodScanResponse;
import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.LabValue;
import com.healthos.healthos.entity.BloodReport;
import com.healthos.healthos.repository.BloodReportRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class BloodService {

    private final BloodReportRepository bloodReportRepository;
    private final ExaService exaService;
    private final GeminiService geminiService;
    private final FallbackRules fallbackRules;
    private final LabRanges labRanges;
    private final CurrentUserService currentUserService;
    private final UserDataService userDataService;
    private final HealthosProperties properties;
    private final ObjectMapper objectMapper;

    public BloodService(
            BloodReportRepository bloodReportRepository,
            ExaService exaService,
            GeminiService geminiService,
            FallbackRules fallbackRules,
            LabRanges labRanges,
            CurrentUserService currentUserService,
            UserDataService userDataService,
            HealthosProperties properties,
            ObjectMapper objectMapper
    ) {
        this.bloodReportRepository = bloodReportRepository;
        this.exaService = exaService;
        this.geminiService = geminiService;
        this.fallbackRules = fallbackRules;
        this.labRanges = labRanges;
        this.currentUserService = currentUserService;
        this.userDataService = userDataService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** Not transactional: the AI call can take seconds and must not hold a database connection. */
    public BloodScanResponse scan(String valuesJson, MultipartFile image) {
        List<LabValue> typed = parseValues(valuesJson);
        byte[] bytes = ImagePayload.bytes(image);
        if (typed.isEmpty() && bytes == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide lab values or an image");
        }
        String prompt = """
                Read the blood report photo if present. Values typed by the user: %s
                List every marker, including the normal ones. If the report prints its own reference range, use that range.
                Return JSON: {"summary": string, "flaggedValues": [{"name": string, "value": string, "unit": string or null, "status": "high|low|normal|unknown", "note": string, "low": number or null, "high": number or null}], "recommendations": [string]}
                "value" is the number only. Copy numbers exactly; use status "unknown" for anything you cannot read clearly.
                If a value was not measured in blood, start its name with what was tested, for example "Urine glucose".
                Copy results such as "1:320", "3+" or "negative" as they are.
                Recommendations must be short and non-diagnostic. Do not diagnose.
                """.formatted(typed.isEmpty() ? "none" : write(typed));

        Optional<JsonNode> ai = Optional.empty();
        String source = "EXA";
        if (bytes != null) {
            ai = geminiService.generateJson(prompt, bytes, ImagePayload.mimeType(image));
            source = "GEMINI";
        }
        if (ai.isEmpty() && !typed.isEmpty()) {
            ai = exaService.generateJson(prompt);
            source = "EXA";
        }
        List<FlaggedValue> asAnswered = ai.map(BloodService::readAiValues).orElse(List.of());
        List<FlaggedValue> aiValues = asAnswered.stream().map(labRanges::fromReport).toList();
        boolean corrected = !asAnswered.stream().map(FlaggedValue::status).toList()
                .equals(aiValues.stream().map(FlaggedValue::status).toList());
        if (typed.isEmpty() && aiValues.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Could not read the values in this photo. Type them instead, for example Glucose 7.2 mmol/L.");
        }

        BloodReport entity = new BloodReport();
        entity.setUserId(currentUserService.id());
        entity.setCreatedAt(Instant.now());

        // Without a photo the AI only saw what was typed, so any other marker in its answer is made up.
        boolean photoRead = "GEMINI".equals(source) && !aiValues.isEmpty();
        List<FlaggedValue> merged = merge(typed.stream().map(labRanges::judge).toList(), aiValues, photoRead);
        FallbackRules.BloodFallback local = fallbackRules.describe(merged);
        // The AI wrote its summary around its own verdicts. If a number was judged differently, that text is wrong.
        boolean aiTextHolds = !aiValues.isEmpty() && !corrected && merged.stream().noneMatch(FlaggedValue::needsAdviceToday)
                && aiValues.stream().allMatch(value -> merged.stream().anyMatch(kept -> kept.key().equals(value.key())
                && String.valueOf(kept.status()).equalsIgnoreCase(value.status())))
                // and it must have seen everything: a value typed next to a photo of another page is not in its text
                && merged.stream().allMatch(kept -> aiValues.stream().anyMatch(value -> kept.key().equals(value.key())
                && String.valueOf(kept.status()).equalsIgnoreCase(value.status())));
        entity.setFlaggedJson(write(merged));
        if (aiTextHolds) {
            String summary = ai.get().path("summary").asText("").trim();
            entity.setSummary(summary.isEmpty() || summary.equals("null") ? local.summary() : summary);
            entity.setRecommendationsJson(write(readStrings(ai.get().path("recommendations").toString())));
            entity.setSource(source);
        } else {
            entity.setSummary(local.summary());
            entity.setRecommendationsJson(write(local.recommendations()));
            // the numbers still came from the AI when a photo was read
            entity.setSource(photoRead ? source : "LOCAL_FALLBACK");
        }
        if (bytes != null && !photoRead) {
            entity.setSummary("The photo could not be read, so only the values you typed were checked. " + entity.getSummary());
        }
        userDataService.removeSampleData(entity.getUserId());
        return toResponse(bloodReportRepository.save(entity));
    }

    /** Comparing a typed number with a known range is arithmetic, so that result wins; the AI fills in the rest. */
    private static List<FlaggedValue> merge(List<FlaggedValue> local, List<FlaggedValue> ai, boolean photoRead) {
        List<FlaggedValue> merged = new ArrayList<>();
        for (FlaggedValue value : local) {
            // without a photo there is no report: a range or unit from the AI would be a guess
            merged.add("unknown".equals(value.status()) && photoRead
                    ? ai.stream().filter(other -> sameReading(other, value)).findFirst().orElse(value)
                    : value);
        }
        if (photoRead) {
            // a number typed without its unit must not hide a different reading on the page; otherwise what was typed wins
            List<FlaggedValue> kept = List.copyOf(merged);
            ai.stream().filter(value -> kept.stream().noneMatch(other -> other.key().equals(value.key())
                    && (!LabRanges.needsUnit(other) || sameReading(value, other)))).forEach(merged::add);
        }
        return merged;
    }

    /** The AI may explain a typed number, never change it. */
    private static boolean sameReading(FlaggedValue ai, FlaggedValue typed) {
        return ai.key().equals(typed.key()) && ai.value().equals(typed.value()) // both are written by LabRanges
                && (typed.unit() == null || LabRanges.sameUnit(ai.unit(), typed.unit()));
    }

    @Transactional
    public void delete(Long id) {
        bloodReportRepository.delete(bloodReportRepository.findByIdAndUserId(id, currentUserService.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Blood report not found")));
    }

    @Transactional(readOnly = true)
    public List<BloodScanResponse> list() {
        return bloodReportRepository.findByUserIdOrderByCreatedAtDesc(currentUserService.id())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public BloodScanResponse toResponse(BloodReport report) {
        return new BloodScanResponse(
                report.getId(),
                report.getSummary(),
                readFlagged(report.getFlaggedJson()),
                readStrings(report.getRecommendationsJson()),
                report.getSource(),
                "LOCAL_FALLBACK".equals(report.getSource()),
                report.getCreatedAt(),
                properties.disclaimer()
        );
    }

    /** Accepts {"glucose": 7.2}, {"glucose": "7.2"}, {"glucose": "<7.2"} and {"glucose": {"value": 7.2, "unit": "mmol/L"}}. */
    private List<LabValue> parseValues(String valuesJson) {
        if (valuesJson == null || valuesJson.isBlank()) {
            return List.of();
        }
        try {
            List<LabValue> parsed = new ArrayList<>();
            for (Map.Entry<String, JsonNode> field : objectMapper.readTree(valuesJson).properties()) {
                // a marker typed twice comes as a list: neither reading may disappear
                for (JsonNode node : field.getValue().isArray() ? field.getValue() : List.of(field.getValue())) {
                    String number = (node.isObject() ? node.path("value") : node).asText("");
                    String unit = node.isObject() ? node.path("unit").asText("") : "";
                    String sign = number.startsWith("<") || number.startsWith(">") ? number.substring(0, 1) : "";
                    double value = Double.parseDouble(number.substring(sign.length()));
                    if (!Double.isFinite(value) || value < 0 || field.getKey().isBlank()) {
                        throw new NumberFormatException(number);
                    }
                    parsed.add(new LabValue(field.getKey().trim(), value, unit.isBlank() ? null : unit.trim(), sign));
                }
            }
            return parsed;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Each value needs a name and a number, for example Glucose 7.2 mmol/L.");
        }
    }

    /** Field by field, so one odd entry (a "high" of "<5.0") does not lose the rest of the page. */
    private static List<FlaggedValue> readAiValues(JsonNode answer) {
        List<FlaggedValue> values = new ArrayList<>();
        for (JsonNode node : answer.path("flaggedValues")) {
            String name = node.path("name").asText("").trim();
            String value = node.path("value").asText("").trim();
            if (name.isEmpty() || value.isEmpty()) {
                continue;
            }
            String status = node.path("status").asText("").trim().toLowerCase();
            String unit = node.path("unit").asText("").trim();
            values.add(new FlaggedValue(name, value, List.of("high", "low", "normal").contains(status) ? status : "unknown",
                    node.path("note").asText(""), unit.isEmpty() || unit.equals("null") ? null : unit,
                    numberOrNull(node.path("low")), numberOrNull(node.path("high")), null));
        }
        return values;
    }

    private static Double numberOrNull(JsonNode node) {
        try {
            return Double.valueOf(node.asText("").trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<FlaggedValue> readFlagged(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            // reports from before this check may hold lines the AI could not read
            return objectMapper.readValue(json, new TypeReference<List<FlaggedValue>>() {
            }).stream().filter(value -> value != null && value.name() != null && value.value() != null).toList();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<String> readStrings(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            // an AI may answer "recommendations": null, or put a null in the list
            List<String> strings = objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
            return strings == null ? List.of() : strings.stream().filter(java.util.Objects::nonNull).toList();
        } catch (Exception ex) {
            return List.of();
        }
    }
}
