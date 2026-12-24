package com.healthos.healthos.service;

import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.LabValue;
import com.healthos.healthos.entity.BloodReport;
import com.healthos.healthos.entity.Medicine;
import com.healthos.healthos.entity.MedicineDose;
import com.healthos.healthos.entity.WaterCheck;
import com.healthos.healthos.repository.BloodReportRepository;
import com.healthos.healthos.repository.ChatMessageRepository;
import com.healthos.healthos.repository.MedicineDoseRepository;
import com.healthos.healthos.repository.MedicineRepository;
import com.healthos.healthos.repository.UserRepository;
import com.healthos.healthos.repository.WaterCheckRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;
import java.util.Optional;
import java.util.Comparator;

/** Everything that acts on one person's records as a whole. */
@Service
public class UserDataService {

    private static final String SAMPLE = "DEMO";
    private static final int SAMPLE_MEDICINE_DAYS = 5;

    private final UserRepository userRepository;
    private final MedicineRepository medicineRepository;
    private final MedicineDoseRepository doseRepository;
    private final BloodReportRepository bloodReportRepository;
    private final WaterCheckRepository waterCheckRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final CurrentUserService currentUserService;
    private final FallbackRules fallbackRules;
    private final ObjectMapper objectMapper;

    public UserDataService(
            UserRepository userRepository,
            MedicineRepository medicineRepository,
            MedicineDoseRepository doseRepository,
            BloodReportRepository bloodReportRepository,
            WaterCheckRepository waterCheckRepository,
            ChatMessageRepository chatMessageRepository,
            CurrentUserService currentUserService,
            FallbackRules fallbackRules,
            ObjectMapper objectMapper
    ) {
        this.userRepository = userRepository;
        this.medicineRepository = medicineRepository;
        this.doseRepository = doseRepository;
        this.bloodReportRepository = bloodReportRepository;
        this.waterCheckRepository = waterCheckRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.currentUserService = currentUserService;
        this.fallbackRules = fallbackRules;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void deleteEverything() {
        Long userId = currentUserService.id();
        doseRepository.deleteByUserId(userId);
        medicineRepository.deleteByUserId(userId);
        bloodReportRepository.deleteByUserId(userId);
        waterCheckRepository.deleteByUserId(userId);
        chatMessageRepository.deleteByUserId(userId);
        if (!userId.equals(currentUserService.findDefaultUserId().orElse(null))) {
            userRepository.deleteById(userId);
        }
    }

    @Transactional
    public void addSampleDataForCurrentUser() {
        if (!addSampleData(currentUserService.id())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sample data is only for an empty account");
        }
    }

    /** Called when a real record is added: invented results must never mix with the user's own. */
    @Transactional
    public void removeSampleData(Long userId) {
        // The newest sample record is never younger than the moment the sample was added, so no answer about it is missed.
        Optional<Instant> added = Stream.of(
                medicineRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().filter(item -> SAMPLE.equals(item.getSource()))
                        .map(item -> item.getCreatedAt().plus(SAMPLE_MEDICINE_DAYS, ChronoUnit.DAYS)),
                bloodReportRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().filter(item -> SAMPLE.equals(item.getSource())).map(BloodReport::getCreatedAt),
                waterCheckRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().filter(item -> SAMPLE.equals(item.getSource())).map(WaterCheck::getCreatedAt)
        ).flatMap(times -> times).max(Comparator.naturalOrder());
        if (added.isEmpty()) {
            return;
        }
        medicineRepository.deleteByUserIdAndSource(userId, SAMPLE); // its doses go with it (ON DELETE CASCADE)
        bloodReportRepository.deleteByUserIdAndSource(userId, SAMPLE);
        waterCheckRepository.deleteByUserIdAndSource(userId, SAMPLE);
        // answers since then quote invented results, and the assistant reads the conversation back
        chatMessageRepository.deleteByUserIdAndCreatedAtGreaterThanEqual(userId, added.get());
    }

    /** @return false, changing nothing, if the user already has records */
    @Transactional
    public boolean addSampleData(Long userId) {
        if (!medicineRepository.findByUserIdOrderByCreatedAtDesc(userId).isEmpty()
                || !bloodReportRepository.findByUserIdOrderByCreatedAtDesc(userId).isEmpty()
                || !waterCheckRepository.findByUserIdOrderByCreatedAtDesc(userId).isEmpty()) {
            return false;
        }
        medicine(userId, "Paracetamol", 2);
        medicine(userId, "Vitamin D", 26);

        blood(userId, 150, 5.2, 16, 5.6);
        blood(userId, 75, 5.5, 19, 5.3);
        blood(userId, 1, 6.1, 27, 4.9);

        water(userId, 20, 7.0, 240.0, 0.6);
        water(userId, 0, 7.2, 120.0, 0.4);
        return true;
    }

    private void medicine(Long userId, String name, int hoursSinceDose) {
        FallbackRules.MedicineFallback info = fallbackRules.medicine(name);
        Instant lastDose = Instant.now().minus(hoursSinceDose, ChronoUnit.HOURS);
        Medicine medicine = new Medicine();
        medicine.setUserId(userId);
        medicine.setName(info.name());
        medicine.setPurpose(info.purpose());
        medicine.setDose(info.dose());
        medicine.setFrequency(info.frequency());
        medicine.setWaterIntakeNote(info.waterIntakeNote());
        medicine.setExplanation("Sample entry, not a recommendation to take this medicine.");
        medicine.setSource(SAMPLE);
        medicine.setLastTakenAt(lastDose);
        medicine.setCreatedAt(Instant.now().minus(SAMPLE_MEDICINE_DAYS, ChronoUnit.DAYS));
        Long id = medicineRepository.save(medicine).getId();
        doseRepository.save(new MedicineDose(userId, id, lastDose));
        doseRepository.save(new MedicineDose(userId, id, lastDose.minus(1, ChronoUnit.DAYS)));
    }

    private void blood(Long userId, int daysAgo, double glucose, double vitaminD, double cholesterol) {
        List<LabValue> values = List.of(
                new LabValue("glucose", glucose, "mmol/L"),
                new LabValue("vitamin_d", vitaminD, "ng/mL"),
                new LabValue("cholesterol", cholesterol, "mmol/L"));
        FallbackRules.BloodFallback judged = fallbackRules.blood(values);
        List<FlaggedValue> flagged = judged.flaggedValues();
        BloodReport report = new BloodReport();
        report.setUserId(userId);
        report.setSummary("Sample report. " + judged.summary());
        report.setFlaggedJson(objectMapper.writeValueAsString(flagged));
        report.setRecommendationsJson(objectMapper.writeValueAsString(judged.recommendations()));
        report.setSource(SAMPLE);
        report.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        bloodReportRepository.save(report);
    }

    private void water(Long userId, int daysAgo, double ph, double tds, double chlorine) {
        FallbackRules.WaterFallback judged = fallbackRules.water(ph, tds, chlorine);
        WaterCheck check = new WaterCheck();
        check.setUserId(userId);
        check.setPh(ph);
        check.setTds(tds);
        check.setChlorine(chlorine);
        check.setVerdict(judged.verdict());
        check.setTriggeredBy(judged.triggeredBy());
        check.setExplanation("Sample check. " + judged.explanation());
        check.setSource(SAMPLE);
        check.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS).minus(4, ChronoUnit.HOURS));
        waterCheckRepository.save(check);
    }
}
