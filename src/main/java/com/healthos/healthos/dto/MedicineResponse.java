package com.healthos.healthos.dto;

import java.time.Instant;
import java.util.List;

public record MedicineResponse(
        Long id,
        String name,
        String purpose,
        String dose,
        String frequency,
        String waterIntakeNote,
        String explanation,
        String source,
        boolean fallback,
        Instant lastTakenAt,
        List<Instant> recentDoses,
        Instant createdAt,
        String disclaimer
) {
}
