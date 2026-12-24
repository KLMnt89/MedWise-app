package com.healthos.healthos.dto;

import java.util.List;

/** {@code healthScore} means nothing until {@code hasData} is true. */
public record DashboardResponse(
        int healthScore,
        boolean hasData,
        List<ScoreFactor> scoreFactors,
        NextStep nextStep,
        List<MedicineResponse> medicines,
        BloodScanResponse latestBlood,
        WaterCheckResponse latestWater,
        String disclaimer
) {

    public record ScoreFactor(String label, int points) {
    }

    /** {@code action} is the screen to open: medicine, blood, water, history, summary or chat. */
    public record NextStep(String title, String body, String action, String actionLabel) {
    }
}
