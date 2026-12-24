package com.healthos.healthos.service;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ExaServiceTest {

    @Test
    void parseJsonFromAnswerReadsObject() {
        var mapper = JsonMapper.builder().build();
        var node = ExaService.parseJsonFromAnswer(mapper, "here {\"verdict\":\"safe\"} extra").orElseThrow();
        assertTrue(node.path("verdict").asText().equals("safe"));
    }
}
