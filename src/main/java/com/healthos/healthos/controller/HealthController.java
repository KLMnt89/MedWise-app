package com.healthos.healthos.controller;

import com.healthos.healthos.config.ExaProperties;
import com.healthos.healthos.dto.HealthResponse;
import com.healthos.healthos.service.GeminiService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final ExaProperties exaProperties;
    private final GeminiService geminiService;

    public HealthController(ExaProperties exaProperties, GeminiService geminiService) {
        this.exaProperties = exaProperties;
        this.geminiService = geminiService;
    }

    @GetMapping({"/", "/api/health"})
    public HealthResponse health() {
        boolean exa = exaProperties.apiKey() != null && !exaProperties.apiKey().isBlank();
        return new HealthResponse("ok", "healthos", exa, geminiService.configured());
    }
}
