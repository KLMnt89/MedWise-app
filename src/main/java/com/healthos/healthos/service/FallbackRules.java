package com.healthos.healthos.service;

import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.LabValue;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class FallbackRules {

    public record MedicineFallback(
            String name,
            String purpose,
            String dose,
            String frequency,
            String waterIntakeNote,
            String explanation
    ) {
    }

    public record WaterFallback(String verdict, String triggeredBy, String explanation, String limits) {
    }

    public record BloodFallback(String summary, List<FlaggedValue> flaggedValues, List<String> recommendations) {
    }

    private final LabRanges labRanges;

    public FallbackRules(LabRanges labRanges) {
        this.labRanges = labRanges;
    }

    private static final Map<String, MedicineFallback> KNOWN_MEDICINES = new LinkedHashMap<>();

    static {
        putMedicine("paracetamol", "Pain and fever relief (general information)",
                "Follow the pack or your pharmacist", "As labelled",
                "Take with a glass of water unless a clinician has advised otherwise.");
        putMedicine("acetaminophen", "Pain and fever relief (general information)",
                "Follow the pack or your pharmacist", "As labelled",
                "Take with a glass of water unless a clinician has advised otherwise.");
        putMedicine("ibuprofen", "Pain and inflammation relief (general information)",
                "Follow the pack or your pharmacist", "As labelled",
                "Often taken with food and water; ask a pharmacist if you have stomach issues.");
        putMedicine("aspirin", "Used in some pain and heart-related regimens (general information)",
                "Only as prescribed or labelled", "As labelled",
                "Take with water; do not start or stop heart-related aspirin without a clinician.");
        putMedicine("metformin", "Used in type 2 diabetes care (general information)",
                "Only as prescribed", "As prescribed",
                "Usually taken with meals and water. Do not change the dose on your own.");
        putMedicine("amoxicillin", "An antibiotic used for some bacterial infections (general information)",
                "Only as prescribed", "As prescribed",
                "Complete the course your clinician prescribed; take with water.");
        putMedicine("omeprazole", "Used to reduce stomach acid (general information)",
                "Only as labelled or prescribed", "As labelled",
                "Often taken before a meal with water.");
        putMedicine("atorvastatin", "Used to lower cholesterol as part of a clinician-led plan",
                "Only as prescribed", "As prescribed",
                "Typically taken with water; timing is set by the prescriber.");
        putMedicine("loratadine", "Used for allergy symptoms (general information)",
                "Follow the pack or your pharmacist", "As labelled",
                "Take with water unless the pack says otherwise.");
        putMedicine("vitamin d", "A vitamin supplement (general information)",
                "Follow the pack or your clinician", "As labelled",
                "Often taken with a meal that contains some fat, plus water.");
    }

    private static void putMedicine(String key, String purpose, String dose, String frequency, String water) {
        KNOWN_MEDICINES.put(key, new MedicineFallback(
                capitalize(key),
                purpose,
                dose,
                frequency,
                water,
                "From a small built-in medicine table. This is not a prescription check."
        ));
    }

    public MedicineFallback medicine(String name) {
        String key = normalize(name);
        for (Map.Entry<String, MedicineFallback> entry : KNOWN_MEDICINES.entrySet()) {
            if (key.contains(entry.getKey())) {
                MedicineFallback known = entry.getValue();
                return new MedicineFallback(
                        name == null || name.isBlank() ? known.name() : name.trim(),
                        known.purpose(),
                        known.dose(),
                        known.frequency(),
                        known.waterIntakeNote(),
                        known.explanation()
                );
            }
        }
        String display = name == null || name.isBlank() ? "Unknown medicine" : name.trim();
        return new MedicineFallback(
                display,
                "Not in the built-in table. Ask a pharmacist what this medicine is for.",
                "Do not guess a dose — use the pack or a clinician",
                "Unknown",
                "If you take it, use water as the pack describes. This app cannot confirm it is right for you.",
                "This name is not in the built-in medicine table. Check the spelling, or read the leaflet in the pack."
        );
    }

    public BloodFallback blood(List<LabValue> values) {
        return describe(values.stream().map(labRanges::judge).toList());
    }

    /** Summary and recommendations for values that have already been judged, by these rules or by the AI. */
    public BloodFallback describe(List<FlaggedValue> judged) {
        List<String> outside = judged.stream().filter(FlaggedValue::outsideRange).map(value -> Wording.markerInSentence(value.name())).toList();
        boolean anyUnknown = judged.stream().anyMatch(value -> "unknown".equals(value.status()));

        List<String> recommendations = new ArrayList<>();
        List<String> urgent = judged.stream().filter(FlaggedValue::needsAdviceToday)
                .map(value -> Wording.markerInSentence(value.name())).toList();
        if (!urgent.isEmpty()) {
            recommendations.add("Check the number first. If it is right, contact a doctor or urgent care today about "
                    + String.join(", ", urgent) + ".");
        }
        if (!outside.isEmpty()) {
            recommendations.add("Ask a clinician to interpret " + String.join(", ", outside)
                    + " in the context of the full report.");
        }
        if (anyUnknown) {
            recommendations.add("Some values could not be compared with a range. See the note next to each one.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("A clinician should still review the full report.");
        }

        String summary;
        if (!outside.isEmpty()) {
            summary = "Outside a general reference range: " + String.join(", ", outside) + ".";
        } else if (!urgent.isEmpty()) {
            summary = "Far outside the reference range, whichever unit it has: " + String.join(", ", urgent) + ".";
        } else if (anyUnknown) {
            summary = "No value was found outside a general reference range, but not every value could be checked.";
        } else {
            summary = "Every value is within a general reference range.";
        }
        return new BloodFallback(summary, judged, recommendations);
    }

    record Usual(double low, double high) {
        boolean outside(Double value) {
            return value != null && (value < low || value > high);
        }
    }

    static final Usual PH = new Usual(6.5, 8.5);
    static final Usual TDS = new Usual(0, 500);
    static final Usual CHLORINE = new Usual(0, 4);

    /**
     * Judges only the readings that were given; any of them may be null. pH and TDS are the EPA secondary standards,
     * chlorine the EPA maximum residual. TDS and chlorine have no lower limit: none is set for health, and
     * bottled or filtered water is naturally low in both.
     */
    public WaterFallback water(Double ph, Double tds, Double chlorine) {
        List<String> issues = new ArrayList<>();
        List<String> checked = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        check("pH", ph, PH, "", checked, missing, issues);
        check("TDS", tds, TDS, " ppm", checked, missing, issues);
        check("chlorine", chlorine, CHLORINE, " mg/L", checked, missing, issues);

        String notChecked = missing.isEmpty() ? "" : " Not measured: " + String.join(", ", missing) + ".";
        String limits = (notChecked + " These readings cannot detect bacteria, lead or other contaminants.").trim();
        if (issues.isEmpty()) {
            return new WaterFallback("safe", null,
                    "Within the usual drinking-water range: " + String.join(", ", checked) + "."
                            + " " + limits, limits);
        }
        return new WaterFallback("caution", String.join(", ", issues),
                "Outside the usual drinking-water range (pH 6.5–8.5, TDS up to 500 ppm, chlorine up to 4 mg/L): "
                        + String.join(", ", issues) + "." + notChecked
                        + " Test again with a fresh strip. If it repeats, ask your water supplier.", limits);
    }

    private static void check(String label, Double value, Usual usual, String unit,
                              List<String> checked, List<String> missing, List<String> issues) {
        if (value == null) {
            missing.add(label);
            return;
        }
        String reading = label + " " + LabRanges.format(value) + unit;
        checked.add(reading);
        if (usual.outside(value)) {
            issues.add(reading);
        }
    }

    private static String normalize(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).trim();
    }

    private static String capitalize(String key) {
        if (key.isEmpty()) {
            return key;
        }
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }
}
