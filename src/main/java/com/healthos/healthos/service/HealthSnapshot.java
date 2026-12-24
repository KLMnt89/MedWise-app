package com.healthos.healthos.service;

import com.healthos.healthos.dto.BloodScanResponse;
import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.MedicineResponse;
import com.healthos.healthos.dto.WaterCheckResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/** What the user has logged, in the form the dashboard and the assistant both need. */
@Service
public class HealthSnapshot {

    /** @param outside markers whose most recent reading, however old, is outside its range
     *  @param notCompared markers whose most recent reading could not be compared with a range */
    public record Snapshot(
            List<MedicineResponse> medicines,
            List<BloodScanResponse> reports,
            List<WaterCheckResponse> waterChecks,
            List<FlaggedValue> outside,
            List<FlaggedValue> notCompared
    ) {
        /** When this marker was last measured, or null. */
        public Instant measuredAt(FlaggedValue value) {
            return reports.stream().filter(report -> report.flaggedValues().contains(value)).findFirst()
                    .map(BloodScanResponse::createdAt).orElse(null);
        }

        public boolean isEmpty() {
            return medicines.isEmpty() && reports.isEmpty() && waterChecks.isEmpty();
        }

        public BloodScanResponse latestReport() {
            return reports.isEmpty() ? null : reports.getFirst();
        }

        public WaterCheckResponse latestWater() {
            return waterChecks.isEmpty() ? null : waterChecks.getFirst();
        }

        /**
         * The newest check with a problem that is still open. A reading is only cleared by measuring that same
         * thing again, and something seen in a photo by any later measurement.
         */
        public Optional<WaterCheckResponse> waterProblem() {
            boolean ph = false;
            boolean tds = false;
            boolean chlorine = false;
            for (WaterCheckResponse check : waterChecks) {
                boolean measured = check.ph() != null || check.tds() != null || check.chlorine() != null;
                if (!measured && !ph && !tds && !chlorine && "caution".equalsIgnoreCase(check.verdict())
                        || !ph && FallbackRules.PH.outside(check.ph())
                        || !tds && FallbackRules.TDS.outside(check.tds())
                        || !chlorine && FallbackRules.CHLORINE.outside(check.chlorine())) {
                    return Optional.of(check);
                }
                ph |= check.ph() != null;
                tds |= check.tds() != null;
                chlorine |= check.chlorine() != null;
            }
            return Optional.empty();
        }
    }

    private final MedicineService medicineService;
    private final BloodService bloodService;
    private final WaterService waterService;

    public HealthSnapshot(MedicineService medicineService, BloodService bloodService, WaterService waterService) {
        this.medicineService = medicineService;
        this.bloodService = bloodService;
        this.waterService = waterService;
    }

    @Transactional(readOnly = true)
    public Snapshot take() {
        List<BloodScanResponse> reports = bloodService.list();
        return new Snapshot(medicineService.list(), reports, waterService.list(),
                recent(reports, false).filter(FlaggedValue::outsideRange).toList(),
                recent(reports, true).filter(HealthSnapshot::unknown).toList());
    }

    /** The newest reading of every marker, however old: only measuring it again settles it. Within one report the most serious one. */
    private static Stream<FlaggedValue> recent(List<BloodScanResponse> newestFirst, boolean includeUnknown) {
        Map<String, FlaggedValue> latest = new LinkedHashMap<>();
        for (BloodScanResponse report : newestFirst) {
            Map<String, FlaggedValue> inReport = new LinkedHashMap<>();
            for (FlaggedValue value : report.flaggedValues()) {
                if (value.name() != null && (includeUnknown || !unknown(value))) {
                    inReport.merge(value.key(), value, (a, b) -> seriousness(b) > seriousness(a) ? b : a);
                }
            }
            inReport.forEach(latest::putIfAbsent);
        }
        return latest.values().stream();
    }

    private static boolean unknown(FlaggedValue value) {
        return !value.outsideRange() && !"normal".equalsIgnoreCase(value.status());
    }

    static int seriousness(FlaggedValue value) {
        return value.needsAdviceToday() ? 3 : value.outsideRange() ? 2 : unknown(value) ? 1 : 0;
    }
}
