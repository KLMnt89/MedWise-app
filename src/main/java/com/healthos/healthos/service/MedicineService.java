package com.healthos.healthos.service;

import tools.jackson.databind.JsonNode;
import com.healthos.healthos.config.HealthosProperties;
import com.healthos.healthos.dto.MedicineResponse;
import com.healthos.healthos.entity.Medicine;
import com.healthos.healthos.entity.MedicineDose;
import com.healthos.healthos.repository.MedicineDoseRepository;
import com.healthos.healthos.repository.MedicineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class MedicineService {

    private static final Object[] LOCKS = Stream.generate(Object::new).limit(64).toArray();

    private final MedicineRepository medicineRepository;
    private final MedicineDoseRepository doseRepository;
    private final ExaService exaService;
    private final GeminiService geminiService;
    private final FallbackRules fallbackRules;
    private final CurrentUserService currentUserService;
    private final UserDataService userDataService;
    private final HealthosProperties properties;
    private final TransactionTemplate transaction;

    public MedicineService(
            MedicineRepository medicineRepository,
            MedicineDoseRepository doseRepository,
            ExaService exaService,
            GeminiService geminiService,
            FallbackRules fallbackRules,
            CurrentUserService currentUserService,
            UserDataService userDataService,
            HealthosProperties properties,
            PlatformTransactionManager transactionManager
    ) {
        this.medicineRepository = medicineRepository;
        this.doseRepository = doseRepository;
        this.exaService = exaService;
        this.geminiService = geminiService;
        this.fallbackRules = fallbackRules;
        this.currentUserService = currentUserService;
        this.userDataService = userDataService;
        this.properties = properties;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Not transactional: the AI call can take seconds and must not hold a database connection. */
    public MedicineResponse scan(String typedName, MultipartFile image) {
        String name = withoutNull(typedName);
        byte[] bytes = ImagePayload.bytes(image);
        if ((name == null || name.isBlank()) && bytes == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a medicine name or an image");
        }
        String prompt = """
                Identify the medicine from the photo and/or this user-entered name: %s
                Return JSON with keys: name, purpose, dose, frequency, waterIntakeNote, explanation, sameMedicine.
                name is what the photo shows, if there is one. sameMedicine is false if the photo shows another medicine than the
                user-entered name, and true otherwise; a brand and its active ingredient are the same medicine.
                dose and frequency must be general (pack/pharmacist/prescriber) — never invent a personal dose.
                """.formatted(name == null ? "" : name);

        boolean hasName = name != null && !name.isBlank();
        Optional<JsonNode> ai = Optional.empty();
        String source = "EXA";
        if (bytes != null) {
            ai = geminiService.generateJson(prompt, bytes, ImagePayload.mimeType(image));
            source = "GEMINI";
        }
        if (ai.isEmpty() && hasName) {
            ai = exaService.generateJson(prompt);
            source = "EXA";
        }
        if (!hasName && (ai.isEmpty() || ai.get().path("name").asText("").isBlank())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Could not read the medicine in this photo. Type its name instead.");
        }
        if (hasName && "GEMINI".equals(source) && differentMedicine(ai.get(), name)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "The photo looks like " + limit(ai.get().path("name").asText().trim())
                    + ", but you typed " + limit(name.trim()) + ". Correct the name, or remove the photo.");
        }
        Long userId = currentUserService.id();
        // what the user typed wins over what the AI made of it
        String finalName = limit(hasName ? name.trim() : withoutNull(ai.get().path("name").asText()).trim());
        // Looking the name up and saving it must not interleave, or a double tap saves the medicine twice. The transaction
        // holds the row, so a dose logged at the same moment is not overwritten.
        Optional<JsonNode> answer = ai;
        String answeredBy = source;
        synchronized (LOCKS[Math.floorMod(userId.hashCode(), LOCKS.length)]) {
            return transaction.execute(status -> save(userId, finalName, bytes != null, answer, answeredBy));
        }
    }

    private MedicineResponse save(Long userId, String finalName, boolean photo, Optional<JsonNode> ai, String source) {
        userDataService.removeSampleData(userId);
        // scanning the same medicine again refreshes it, so its dose log stays in one place
        Medicine entity = medicineRepository.findFirstByUserIdAndNameIgnoreCase(userId, finalName).orElseGet(() -> {
            Medicine created = new Medicine();
            created.setUserId(userId);
            created.setCreatedAt(Instant.now());
            return created;
        });
        entity.setName(finalName);
        String photoNote = photo && !"GEMINI".equals(source)
                ? "The photo could not be read, so this is based on the name you typed. " : "";
        if (ai.isPresent() && (!ai.get().path("purpose").asText("").isBlank()
                || !ai.get().path("dose").asText("").isBlank()
                || !ai.get().path("explanation").asText("").isBlank())) {
            JsonNode node = ai.get();
            entity.setPurpose(text(node, "purpose", null));
            entity.setDose(limit(text(node, "dose", "Follow the pack or a pharmacist")));
            entity.setFrequency(limit(text(node, "frequency", "As labelled")));
            entity.setWaterIntakeNote(text(node, "waterIntakeNote", "Take with water unless a clinician advised otherwise."));
            entity.setExplanation(photoNote + text(node, "explanation", "General information only."));
            entity.setSource(source);
        } else if (entity.getId() == null || "LOCAL_FALLBACK".equals(entity.getSource())) {
            // details an AI gave earlier are better than this table, so they are kept
            FallbackRules.MedicineFallback fallback = fallbackRules.medicine(finalName);
            entity.setPurpose(fallback.purpose());
            entity.setDose(fallback.dose());
            entity.setFrequency(fallback.frequency());
            entity.setWaterIntakeNote(fallback.waterIntakeNote());
            entity.setExplanation(photoNote + fallback.explanation());
            entity.setSource("LOCAL_FALLBACK");
        }
        return toResponse(medicineRepository.save(entity));
    }

    @Transactional
    public MedicineResponse markTaken(Long id, String requestId) {
        Medicine medicine = owned(id);
        String request = requestId == null || !requestId.matches("[\\w-]{8,64}") ? null : requestId;
        if (request != null && doseRepository.existsByMedicineIdAndRequestId(id, request)) {
            return toResponse(medicine); // the answer to the first try got lost
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        MedicineDose dose = new MedicineDose(medicine.getUserId(), id, now);
        dose.setRequestId(request);
        doseRepository.save(dose);
        medicine.setLastTakenAt(now);
        return toResponse(medicineRepository.save(medicine));
    }

    /** @param takenAt the dose the user saw as the last one. If it is already gone, an earlier dose must not go too. */
    @Transactional
    public MedicineResponse undoTaken(Long id, Instant takenAt) {
        Medicine medicine = owned(id);
        doseRepository.findFirstByMedicineIdOrderByTakenAtDesc(id)
                .filter(dose -> takenAt == null || dose.getTakenAt().truncatedTo(ChronoUnit.MILLIS).equals(takenAt.truncatedTo(ChronoUnit.MILLIS)))
                .ifPresent(doseRepository::delete);
        doseRepository.flush();
        medicine.setLastTakenAt(doseRepository.findFirstByMedicineIdOrderByTakenAtDesc(id)
                .map(MedicineDose::getTakenAt).orElse(null));
        return toResponse(medicineRepository.save(medicine));
    }

    @Transactional
    public void delete(Long id) {
        Medicine medicine = owned(id);
        doseRepository.deleteByMedicineId(id);
        medicineRepository.delete(medicine);
    }

    @Transactional(readOnly = true)
    public List<MedicineResponse> list() {
        Long userId = currentUserService.id();
        Map<Long, List<Instant>> doses = recentDoses(userId);
        return medicineRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(medicine -> toResponse(medicine, doses.getOrDefault(medicine.getId(), List.of())))
                .toList();
    }

    private Medicine owned(Long id) {
        return medicineRepository.findByIdAndUserId(id, currentUserService.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medicine not found"));
    }

    private Map<Long, List<Instant>> recentDoses(Long userId) {
        return doseRepository.findByUserIdAndTakenAtGreaterThanEqualOrderByTakenAtDesc(
                        userId, Instant.now().minus(30, ChronoUnit.DAYS))
                .stream()
                .collect(Collectors.groupingBy(MedicineDose::getMedicineId,
                        Collectors.mapping(MedicineDose::getTakenAt, Collectors.toList())));
    }

    private MedicineResponse toResponse(Medicine medicine) {
        return toResponse(medicine, recentDoses(medicine.getUserId()).getOrDefault(medicine.getId(), List.of()));
    }

    private MedicineResponse toResponse(Medicine medicine, List<Instant> recentDoses) {
        return new MedicineResponse(
                medicine.getId(),
                medicine.getName(),
                medicine.getPurpose(),
                medicine.getDose(),
                medicine.getFrequency(),
                medicine.getWaterIntakeNote(),
                medicine.getExplanation(),
                medicine.getSource(),
                "LOCAL_FALLBACK".equals(medicine.getSource()),
                medicine.getLastTakenAt(),
                recentDoses,
                medicine.getCreatedAt(),
                properties.disclaimer()
        );
    }

    /** One medicine's name must never be saved with another one's purpose and dose. */
    private static boolean differentMedicine(JsonNode answer, String typed) {
        String seen = answer.path("name").asText("").trim().toLowerCase();
        String wanted = typed.trim().toLowerCase();
        if (seen.isEmpty() || seen.equals(wanted)) {
            return false;
        }
        String same = answer.path("sameMedicine").asText("").toLowerCase();
        return same.equals("false") || !same.equals("true") && !seen.contains(wanted) && !wanted.contains(seen);
    }

    /** The name is also used in a query, where TextConverter does not apply. */
    private static String withoutNull(String text) {
        return text == null ? null : text.replace("\0", "");
    }

    /** The columns hold 255 characters; an AI answer can be longer. */
    private static String limit(String value) {
        return value == null || value.length() <= 255 ? value : value.substring(0, 254) + "…";
    }

    private static String text(JsonNode node, String field, String fallback) {
        // an AI may answer with a list or null; asText() without a default throws on a list
        String value = node.path(field).asText("");
        return value.isBlank() || value.equals("null") ? fallback : value;
    }
}
