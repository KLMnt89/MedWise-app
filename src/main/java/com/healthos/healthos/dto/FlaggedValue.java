package com.healthos.healthos.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.healthos.healthos.service.LabRanges;

/**
 * One marker from a report. {@code unit}, {@code low} and {@code high} are null when no reference range applies.
 * {@code urgent} marks a value so far outside its range that it should not wait for the next appointment.
 */
public record FlaggedValue(String name, String value, String status, String note, String unit, Double low, Double high,
                           Boolean urgent) {

    /** Same for every spelling of one marker ("LDL", "ldl_cholesterol"), so readings can be followed over time. */
    @JsonProperty(value = "key", access = JsonProperty.Access.READ_ONLY)
    public String key() {
        return LabRanges.key(name);
    }

    public boolean needsAdviceToday() {
        return Boolean.TRUE.equals(urgent);
    }

    public boolean outsideRange() {
        return "high".equalsIgnoreCase(status) || "low".equalsIgnoreCase(status);
    }
}
