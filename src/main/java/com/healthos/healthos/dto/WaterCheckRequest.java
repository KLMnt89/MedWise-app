package com.healthos.healthos.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

public record WaterCheckRequest(
        @DecimalMin("0.0") @DecimalMax("14.0") Double ph,
        @DecimalMin("0.0") @DecimalMax("10000.0") Double tds,
        @DecimalMin("0.0") @DecimalMax("20.0") Double chlorine
) {
}
