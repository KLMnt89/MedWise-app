package com.healthos.healthos.dto;

public record HealthResponse(String status, String service, boolean exaConfigured, boolean photoReadingConfigured) {
}
