package com.healthos.healthos.dto;

/** A lab value the user typed. {@code unit} is null when they did not give one; {@code sign} is "<", ">" or empty. */
public record LabValue(String name, double value, String unit, String sign) {

    public LabValue(String name, double value, String unit) {
        this(name, value, unit, "");
    }
}
