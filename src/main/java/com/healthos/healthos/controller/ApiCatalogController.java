package com.healthos.healthos.controller;

import com.healthos.healthos.config.HealthosProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class ApiCatalogController {

    private final HealthosProperties properties;

    public ApiCatalogController(HealthosProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/api")
    public Map<String, Object> catalog() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "healthos");
        body.put("disclaimer", properties.disclaimer());
        body.put("endpoints", List.of(
                endpoint("GET", "/api/health", "Liveness, and which AI providers are configured."),
                endpoint("GET", "/api/dashboard", "Score with its reasons, next step, medicines, latest blood and water."),
                endpoint("POST", "/api/medicine/scan", "Multipart: name and/or image."),
                endpoint("POST", "/api/medicine/{id}/taken", "Log a dose."),
                endpoint("DELETE", "/api/medicine/{id}/taken", "Undo the latest dose."),
                endpoint("GET", "/api/medicine", "Medicines with the doses of the last 30 days."),
                endpoint("DELETE", "/api/medicine/{id}", "Delete a medicine and its doses."),
                endpoint("POST", "/api/blood/scan", "Multipart: image and/or values, for example {\"glucose\": {\"value\": 7.2, \"unit\": \"mmol/L\"}}."),
                endpoint("GET", "/api/blood", "Blood report history."),
                endpoint("DELETE", "/api/blood/{id}", "Delete a blood report."),
                endpoint("POST", "/api/water/check", "JSON with any of ph, tds, chlorine; or multipart with a photo."),
                endpoint("GET", "/api/water", "Water check history."),
                endpoint("DELETE", "/api/water/{id}", "Delete a water check."),
                endpoint("POST", "/api/chat", "JSON: {\"message\":\"...\"}. Exa, then Gemini, then an answer built from the log."),
                endpoint("GET", "/api/chat", "Chat history (same as GET /api/chat/history)."),
                endpoint("DELETE", "/api/chat", "Clear the chat."),
                endpoint("POST", "/api/me/sample-data", "Fill an empty account with sample data."),
                endpoint("DELETE", "/api/me", "Delete everything stored for this device.")
        ));
        return body;
    }

    private static Map<String, String> endpoint(String method, String path, String summary) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("method", method);
        row.put("path", path);
        row.put("summary", summary);
        return row;
    }
}
