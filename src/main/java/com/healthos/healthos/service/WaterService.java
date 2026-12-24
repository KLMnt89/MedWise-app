package com.healthos.healthos.service;

import tools.jackson.databind.JsonNode;
import com.healthos.healthos.config.HealthosProperties;
import com.healthos.healthos.dto.WaterCheckResponse;
import com.healthos.healthos.entity.WaterCheck;
import com.healthos.healthos.repository.WaterCheckRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class WaterService {

    private final WaterCheckRepository waterCheckRepository;
    private final ExaService exaService;
    private final GeminiService geminiService;
    private final FallbackRules fallbackRules;
    private final CurrentUserService currentUserService;
    private final UserDataService userDataService;
    private final HealthosProperties properties;

    public WaterService(
            WaterCheckRepository waterCheckRepository,
            ExaService exaService,
            GeminiService geminiService,
            FallbackRules fallbackRules,
            CurrentUserService currentUserService,
            UserDataService userDataService,
            HealthosProperties properties
    ) {
        this.waterCheckRepository = waterCheckRepository;
        this.exaService = exaService;
        this.geminiService = geminiService;
        this.fallbackRules = fallbackRules;
        this.currentUserService = currentUserService;
        this.userDataService = userDataService;
        this.properties = properties;
    }

    /** Not transactional: the AI call can take seconds and must not hold a database connection. */
    public WaterCheckResponse check(Double ph, Double tds, Double chlorine, MultipartFile image) {
        boolean hasReadings = ph != null || tds != null || chlorine != null;
        byte[] photo = ImagePayload.bytes(image);
        if (!hasReadings && photo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a pH, TDS or chlorine reading, or a photo of the water");
        }
        if (outOfBounds(ph, 14) || outOfBounds(tds, 10000) || outOfBounds(chlorine, 20)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "pH, TDS, or chlorine is outside the allowed range");
        }

        WaterCheck entity = new WaterCheck();
        entity.setUserId(currentUserService.id());
        entity.setPh(ph);
        entity.setTds(tds);
        entity.setChlorine(chlorine);
        entity.setCreatedAt(Instant.now());
        if (hasReadings) {
            judgeReadings(entity);
        } else {
            describePhoto(entity, photo, ImagePayload.mimeType(image));
        }
        userDataService.removeSampleData(entity.getUserId());
        return toResponse(waterCheckRepository.save(entity));
    }

    /** The verdict is a range comparison and always local. The AI only explains it, and only if it agrees. */
    private void judgeReadings(WaterCheck entity) {
        FallbackRules.WaterFallback local = fallbackRules.water(entity.getPh(), entity.getTds(), entity.getChlorine());
        entity.setVerdict(local.verdict());
        entity.setTriggeredBy(local.triggeredBy());
        entity.setExplanation(local.explanation());
        entity.setSource("LOCAL_FALLBACK");

        String prompt = """
                Explain these drinking-water readings in plain language (null means not measured).
                pH=%s, TDS=%s ppm, chlorine=%s mg/L. Compared with usual ranges the verdict is "%s"%s.
                Return JSON: {"verdict":"safe"|"caution", "explanation": string}
                Do not claim the water is definitely safe for a specific person.
                """.formatted(entity.getPh(), entity.getTds(), entity.getChlorine(), local.verdict(),
                local.triggeredBy() == null ? "" : " because of " + local.triggeredBy());
        exaService.generateJson(prompt)
                .filter(node -> local.verdict().equalsIgnoreCase(node.path("verdict").asText("")))
                .map(node -> node.path("explanation").asText(""))
                .filter(text -> !text.isBlank())
                .ifPresent(text -> {
                    // what was not measured must be said whoever does the explaining
                    entity.setExplanation(text.trim() + " " + local.limits());
                    entity.setSource("EXA");
                });
    }

    /** A photo can show a problem but never rule one out, so the best it can earn is "inconclusive". */
    private void describePhoto(WaterCheck entity, byte[] photo, String mimeType) {
        String prompt = """
                Look at this photo of water or a water test strip and say in plain language what is visible.
                Return JSON: {"verdict":"inconclusive"|"caution", "triggeredBy": string or null, "explanation": string}
                Use "caution" only for a visible problem. Do not invent lab numbers. Never say the water is safe.
                """;
        JsonNode node = geminiService.generateJson(prompt, photo, mimeType)
                .filter(answer -> !answer.path("explanation").asText("").isBlank())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Could not read this photo. Enter the strip readings instead."));
        entity.setVerdict("caution".equalsIgnoreCase(node.path("verdict").asText("")) ? "caution" : "inconclusive");
        String trigger = node.path("triggeredBy").asText("");
        entity.setTriggeredBy(trigger.isBlank() || "null".equals(trigger) ? null
                : trigger.substring(0, Math.min(trigger.length(), 255)));
        entity.setExplanation(node.path("explanation").asText());
        entity.setSource("GEMINI");
    }

    private static boolean outOfBounds(Double value, double max) {
        return value != null && !(value >= 0 && value <= max);
    }

    @Transactional
    public void delete(Long id) {
        waterCheckRepository.delete(waterCheckRepository.findByIdAndUserId(id, currentUserService.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Water check not found")));
    }

    @Transactional(readOnly = true)
    public List<WaterCheckResponse> list() {
        return waterCheckRepository.findByUserIdOrderByCreatedAtDesc(currentUserService.id())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public WaterCheckResponse toResponse(WaterCheck check) {
        if (check.getPh() != null || check.getTds() != null || check.getChlorine() != null) {
            FallbackRules.WaterFallback now = fallbackRules.water(check.getPh(), check.getTds(), check.getChlorine());
            if (!now.verdict().equalsIgnoreCase(check.getVerdict())) {
                // saved under older limits: the badge must agree with the next step, which uses today's
                return new WaterCheckResponse(check.getId(), check.getPh(), check.getTds(), check.getChlorine(), now.verdict(),
                        now.triggeredBy(), now.explanation(), "LOCAL_FALLBACK", true, check.getCreatedAt(), properties.disclaimer());
            }
        }
        return new WaterCheckResponse(
                check.getId(),
                check.getPh(),
                check.getTds(),
                check.getChlorine(),
                check.getVerdict(),
                check.getTriggeredBy(),
                check.getExplanation(),
                check.getSource(),
                "LOCAL_FALLBACK".equals(check.getSource()),
                check.getCreatedAt(),
                properties.disclaimer()
        );
    }
}
