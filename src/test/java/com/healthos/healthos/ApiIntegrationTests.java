package com.healthos.healthos;

import com.healthos.healthos.service.ExaService;
import com.healthos.healthos.service.GeminiService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ApiIntegrationTests {

    private static final String DEVICE = "X-Device-Key";
    private static final String KEY_A = "a".repeat(64);
    private static final String KEY_B = "b".repeat(64);
    private static final String KEY_C = "c".repeat(64);
    private static final String KEY_D = "d".repeat(64);
    private static final String KEY_E = "e".repeat(64);
    private static final String KEY_F = "f".repeat(64);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExaService exaService;

    @MockitoBean
    private GeminiService geminiService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void healthIsOk() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.exaConfigured").value(false));
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void catalogListsFeatureEndpoints() throws Exception {
        mockMvc.perform(get("/api"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endpoints").isArray())
                .andExpect(jsonPath("$.disclaimer").exists());
    }

    @Test
    void medicineScanFallsBackWhenExaIsEmpty() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());

        mockMvc.perform(multipart("/api/medicine/scan").param("name", "paracetamol"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallback").value(true))
                .andExpect(jsonPath("$.name").value("paracetamol"))
                .andExpect(jsonPath("$.disclaimer").exists());
    }

    @Test
    void unreadablePhotosAskForTypingInsteadOfGuessing() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        for (String path : new String[] {"/api/medicine/scan", "/api/blood/scan"}) {
            mockMvc.perform(multipart(path).file(photo()))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("instead")));
        }
    }

    @Test
    void photosAreReadByVisionAi() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"name\":\"Loratadine\",\"purpose\":\"Allergy symptoms\"}")));
        mockMvc.perform(multipart("/api/medicine/scan").file(photo()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Loratadine"))
                .andExpect(jsonPath("$.source").value("GEMINI"));

        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":\"One value is high.\",\"flaggedValues\":[{\"name\":\"glucose\",\"value\":\"7.2\",\"status\":\"high\",\"note\":\"\"}],\"recommendations\":[]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(photo()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flaggedValues[0].status").value("high"))
                .andExpect(jsonPath("$.source").value("GEMINI"));
    }

    private static org.springframework.mock.web.MockMultipartFile photo() {
        return new org.springframework.mock.web.MockMultipartFile(
                "image", "photo.jpg", "image/jpeg", new byte[] {1, 2, 3});
    }

    @Test
    void medicineListAndTakenWork() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());

        MvcResult created = mockMvc.perform(multipart("/api/medicine/scan").param("name", "ibuprofen"))
                .andExpect(status().isOk())
                .andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id").toString();

        mockMvc.perform(post("/api/medicine/" + id + "/taken"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastTakenAt").exists());

        mockMvc.perform(get("/api/medicine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void bloodScanFallsBackAndLists() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());

        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"glucose\": 7.2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fallback").value(true))
                .andExpect(jsonPath("$.flaggedValues").isArray())
                .andExpect(jsonPath("$.disclaimer").exists());

        mockMvc.perform(get("/api/blood"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void waterCheckUsesLocalRulesWhenExaFails() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/water/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ph\":7.2,\"tds\":120,\"chlorine\":0.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("safe"))
                .andExpect(jsonPath("$.fallback").value(true));

        mockMvc.perform(get("/api/water"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void unreadableWaterPhotoIsNotSavedAsAResult() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        mockMvc.perform(multipart("/api/water/check").file(photo()).header(DEVICE, KEY_C))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/api/water").header(DEVICE, KEY_C)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void waterPhotoIsNeverCalledSafe() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"verdict\":\"safe\",\"explanation\":\"Looks clear.\"}")));
        mockMvc.perform(multipart("/api/water/check").file(photo()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("inconclusive"));
    }

    @Test
    void aiCannotOverruleAReadingThatIsOutOfRange() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"verdict\":\"safe\",\"explanation\":\"All good.\"}")));
        mockMvc.perform(post("/api/water/check").contentType(MediaType.APPLICATION_JSON).content("{\"ph\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("caution"))
                .andExpect(jsonPath("$.explanation").value(org.hamcrest.Matchers.containsString("pH 5")));

        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":\"All fine\",\"flaggedValues\":[{\"name\":\"Glucose\",\"value\":25,\"status\":\"normal\"}],\"recommendations\":[]}")));
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"glucose\":{\"value\":25,\"unit\":\"mmol/L\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flaggedValues", hasSize(1)))
                .andExpect(jsonPath("$.flaggedValues[0].status").value("high"))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("Outside")));
    }

    @Test
    void criticalValueReadFromAPhotoIsNeverRoutine() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":\"Looks fine\",\"flaggedValues\":[{\"name\":\"Potassium\",\"value\":6.8,\"unit\":\"mmol/L\",\"status\":\"normal\"}],\"recommendations\":[]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "1".repeat(64)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flaggedValues[0].status").value("high"))
                .andExpect(jsonPath("$.flaggedValues[0].urgent").value(true))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("potassium")))
                .andExpect(jsonPath("$.recommendations[0]").value(org.hamcrest.Matchers.containsString("today")))
                .andExpect(jsonPath("$.source").value("GEMINI"));
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "1".repeat(64)))
                .andExpect(jsonPath("$.nextStep.title").value(org.hamcrest.Matchers.containsString("today")));
    }

    @Test
    void chatUsesGeminiWhenExaHasNoAnswer() throws Exception {
        when(exaService.chatReply(anyString())).thenReturn("");
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree("{\"reply\":\"Hello\"}")));
        mockMvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                .andExpect(jsonPath("$.content").value("Hello"))
                .andExpect(jsonPath("$.source").value("GEMINI"));
    }

    @Test
    void typedReportHasOnlyWhatWasTyped() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":\"x\",\"flaggedValues\":[{\"name\":\"LDL Cholesterol\",\"value\":\"4.0\",\"status\":\"high\"},{\"name\":\"Iron\",\"value\":\"3\",\"status\":\"low\"}],\"recommendations\":[]}")));
        scanBlood("2", "{\"ldl\":{\"value\":4.0,\"unit\":\"mmol/L\"}}")
                .andExpect(jsonPath("$.flaggedValues", hasSize(1)))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.not("x")));
    }

    @Test
    void aNormalReadingUnderAnotherSpellingClearsTheOldOne() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(exaService.chatReply(anyString())).thenReturn("");
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        scanBlood("3", "{\"LDL Cholesterol\":{\"value\":4.4,\"unit\":\"mmol/L\"}}");
        scanBlood("3", "{\"ldl\":{\"value\":2.5,\"unit\":\"mmol/L\"}}");
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "3".repeat(64)))
                .andExpect(jsonPath("$.healthScore").value(100));
        mockMvc.perform(post("/api/chat").header(DEVICE, "3".repeat(64)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Is my cholesterol getting better?\"}"))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("2.5 mmol/L, within the reference range (")))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("4.4 mmol/L (")))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("lower than last time. It was outside the range before and is inside it now.")));
    }

    @Test
    void sampleDataLeavesWhenRealDataArrives() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, "4".repeat(64))).andExpect(status().isNoContent());
        scanBlood("4", "{\"ldl\":{\"value\":2.5,\"unit\":\"mmol/L\"}}");
        mockMvc.perform(get("/api/blood").header(DEVICE, "4".repeat(64))).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/medicine").header(DEVICE, "4".repeat(64))).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/water").header(DEVICE, "4".repeat(64))).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void aPhotoDoesNotHideAFailedWaterTest() throws Exception {
        String key = "5".repeat(64);
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"verdict\":\"inconclusive\",\"explanation\":\"Looks clear\"}")));
        mockMvc.perform(post("/api/water/check").header(DEVICE, key).contentType(MediaType.APPLICATION_JSON).content("{\"ph\":9.5}"))
                .andExpect(jsonPath("$.verdict").value("caution"));
        mockMvc.perform(multipart("/api/water/check").file(photo()).header(DEVICE, key))
                .andExpect(jsonPath("$.verdict").value("inconclusive"));
        mockMvc.perform(get("/api/dashboard").header(DEVICE, key))
                .andExpect(jsonPath("$.nextStep.title").value("Test your water again"));
    }

    @Test
    void anAiOutageKeepsMedicineDetails() throws Exception {
        String key = "6".repeat(64);
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"purpose\":\"Lowers blood pressure\",\"explanation\":\"x\"}"))).thenReturn(Optional.empty());
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(multipart("/api/medicine/scan").param("name", "Zorvexilon").header(DEVICE, key))
                    .andExpect(jsonPath("$.purpose").value("Lowers blood pressure"));
        }
    }

    @Test
    void anUnreadPhotoIsSaidAndAReadOneFillsInTheUnit() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "1a".repeat(32)).param("values", "{\"glucose\":{\"value\":5.2,\"unit\":\"mmol/L\"}}"))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("photo could not be read")));
        mockMvc.perform(multipart("/api/medicine/scan").file(photo()).header(DEVICE, "1a".repeat(32)).param("name", "Ibuprofen"))
                .andExpect(jsonPath("$.explanation").value(org.hamcrest.Matchers.containsString("photo could not be read")));

        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"flaggedValues\":[{\"name\":\"Glucose\",\"value\":\"25\",\"unit\":\"mmol/L\",\"status\":\"high\"}]}")));
        for (String typed : new String[]{"25", "2.5"}) {
            mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "1a".repeat(32)).param("values", "{\"glucose\":" + typed + "}"))
                    .andExpect(jsonPath("$.flaggedValues[?(@.urgent == true)]", hasSize(1)));
        }
    }

    @Test
    void aTypedCorrectionReplacesThePhotosReading() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"flaggedValues\":[{\"name\":\"Ferritin\",\"value\":\"200\",\"unit\":\"ng/mL\",\"status\":\"high\"}]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "8a".repeat(32)).param("values", "{\"ferritin\":{\"value\":20,\"unit\":\"ng/mL\"}}"))
                .andExpect(jsonPath("$.flaggedValues", hasSize(1))).andExpect(jsonPath("$.flaggedValues[0].value").value("20"));
    }

    @Test
    void aQuestionAboutOneMarkerGetsAnAnswerAboutThatMarker() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(exaService.chatReply(anyString())).thenReturn("");
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, "ab".repeat(32))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/chat").header(DEVICE, "ab".repeat(32)).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Is my sugar getting better?\"}"))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("Glucose: 6.1 mmol/L, above the reference range")))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("higher than last time. It was inside the range before.")))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Vitamin"))));
        mockMvc.perform(post("/api/chat").header(DEVICE, "ab".repeat(32)).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Explain my blood report\"}"))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("Vitamin D")));
    }

    @Test
    void anOldUrgentReadingAsksForAFollowUpInsteadOfSayingToday() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        scanBlood("bc", "{\"potassium\":{\"value\":6.2,\"unit\":\"mmol/L\"}}");
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "bc".repeat(32))).andExpect(jsonPath("$.nextStep.title").value("Get medical advice today about your potassium"));
        var report = bloodReports.findAll().getLast();
        report.setCreatedAt(java.time.Instant.now().minus(java.time.Duration.ofDays(100)));
        bloodReports.save(report);
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "bc".repeat(32))).andExpect(jsonPath("$.nextStep.title").value("Follow up on your potassium"))
                .andExpect(jsonPath("$.nextStep.body").value(org.hamcrest.Matchers.containsString("100 days ago")));
    }

    @Test
    void aMarkerNameInsideAnotherWordIsNotAQuestionAboutIt() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(exaService.chatReply(anyString())).thenReturn("");
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        scanBlood("cd", "{\"glucose\":{\"value\":9,\"unit\":\"mmol/L\"},\"alt\":20,\"ast\":20}");
        for (String question : new String[]{"Explain my last blood report", "How is my health?"}) {
            mockMvc.perform(post("/api/chat").header(DEVICE, "cd".repeat(32)).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"" + question + "\"}"))
                    .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("Glucose 9 mmol/L")));
        }
    }

    @Test
    void aDoubleTapSavesAMedicineOnce() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        String key = "de".repeat(32);
        mockMvc.perform(get("/api/medicine").header(DEVICE, key)).andExpect(jsonPath("$", hasSize(0)));
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var calls = java.util.stream.IntStream.range(0, 8).mapToObj(i -> threads.submit(() ->
                    mockMvc.perform(multipart("/api/medicine/scan").param("name", "Ibuprofen").header(DEVICE, key)).andReturn().getResponse().getStatus())).toList();
            for (var call : calls) {
                org.junit.jupiter.api.Assertions.assertEquals(200, call.get());
            }
        }
        mockMvc.perform(get("/api/medicine").header(DEVICE, key)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void anOldAbnormalResultIsNotForgotten() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        scanBlood("ef", "{\"potassium\":{\"value\":6.5,\"unit\":\"mmol/L\"}}");
        var report = bloodReports.findAll().getLast();
        report.setCreatedAt(java.time.Instant.now().minus(java.time.Duration.ofDays(400)));
        bloodReports.save(report);
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "ef".repeat(32))).andExpect(jsonPath("$.healthScore").value(85))
                .andExpect(jsonPath("$.nextStep.title").value("Follow up on your potassium"))
                .andExpect(jsonPath("$.nextStep.body").value(org.hamcrest.Matchers.containsString("400 days ago")));
    }

    @Test
    void chatFromBeforeTheSampleDataIsKept() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(exaService.chatReply(anyString())).thenReturn("An answer");
        String key = "fa".repeat(32);
        mockMvc.perform(post("/api/chat").header(DEVICE, key).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"before the sample\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, key)).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/chat").header(DEVICE, key).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"about the sample\"}")).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/medicine/scan").param("name", "Ibuprofen").header(DEVICE, key)).andExpect(status().isOk());
        mockMvc.perform(get("/api/chat").header(DEVICE, key)).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].content").value("before the sample"));
    }

    @Test
    void takenAndUndoAtTheSameTimeNeverFail() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        String key = "fb".repeat(32);
        mockMvc.perform(multipart("/api/medicine/scan").param("name", "Ibuprofen").header(DEVICE, key)).andExpect(status().isOk());
        String list = mockMvc.perform(get("/api/medicine").header(DEVICE, key)).andReturn().getResponse().getContentAsString();
        String path = "/api/medicine/" + com.jayway.jsonpath.JsonPath.read(list, "$[0].id") + "/taken";
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var calls = java.util.stream.IntStream.range(0, 40).mapToObj(i -> threads.submit(() ->
                    mockMvc.perform((i % 2 == 0 ? post(path) : delete(path)).header(DEVICE, key)).andReturn().getResponse().getStatus())).toList();
            for (var call : calls) {
                org.junit.jupiter.api.Assertions.assertEquals(200, call.get());
            }
        }
    }

    @Test
    void aNumberOrUnitInAnUnusualFormatIsReadAndNeverFailsTheScan() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(new tools.jackson.databind.ObjectMapper().readTree("""
                {"summary":"Read","flaggedValues":[
                 {"name":"RBC","value":"4.500.000,0","unit":"/uL","status":"normal","low":4000000,"high":6000000},
                 {"name":"Platelets","value":"1.250.000","unit":"/uL","status":"high","low":150000,"high":400000},
                 {"name":"Potassium","value":"6.8","unit":"mmol / L","status":"high"},
                 {"name":"CRP","value":"<0.5","unit":"mg/L","status":"normal","low":0,"high":5}]}""")));
        mockMvc.perform(multipart("/api/blood/scan").file(new org.springframework.mock.web.MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0}))
                        .header(DEVICE, "fc".repeat(32))).andExpect(status().isOk())
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='RBC')].status").value("normal"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Platelets')].status").value("high"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Potassium')].urgent").value(true))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Potassium')].unit").value("mmol/L"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='CRP')].status").value("normal"));
    }

    @Test
    void aHealthyNumberInTheWrongUnitIsNotAnEmergency() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        for (String mixedUp : new String[]{"{\"hemoglobin\":{\"value\":14,\"unit\":\"g/L\"}}", "{\"glucose\":{\"value\":95,\"unit\":\"mmol/L\"}}"}) {
            mockMvc.perform(multipart("/api/blood/scan").param("values", mixedUp).header(DEVICE, "ac".repeat(32)))
                    .andExpect(jsonPath("$.flaggedValues[0].status").value("unknown"))
                    .andExpect(jsonPath("$.flaggedValues[0].note").value(org.hamcrest.Matchers.containsString("is the unit")));
        }
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"glucose\":{\"value\":45,\"unit\":\"mmol/L\"}}").header(DEVICE, "ac".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues[0].urgent").value(true))
                .andExpect(jsonPath("$.flaggedValues[0].note").value(org.hamcrest.Matchers.startsWith("Check the number and the unit first")));
    }

    @Test
    void aLongReportNeverHidesTheAbnormalValue() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        when(exaService.chatReply(anyString())).thenReturn("");
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.empty());
        StringBuilder values = new StringBuilder("{");
        for (int i = 0; i < 40; i++) {
            values.append("\"marker").append(i).append("\":").append(i).append(',');
        }
        scanBlood("ad", values + "\"potassium\":{\"value\":6.8,\"unit\":\"mmol/L\"}}");
        mockMvc.perform(post("/api/chat").header(DEVICE, "ad".repeat(32)).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Explain my last blood report\"}"))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("Potassium 6.8 mmol/L")))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("and 11 more, not listed here")));
    }

    @Test
    void aDotBetweenThousandsIsReadWithTheHelpOfTheRange() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(new tools.jackson.databind.ObjectMapper().readTree("""
                {"summary":"Read","flaggedValues":[
                 {"name":"Platelets","value":"250.000","unit":"/uL","status":"normal","low":150000,"high":400000},
                 {"name":"Leukocytes","value":"6.500","unit":"/uL","status":"normal","low":4000,"high":11000},
                 {"name":"Triglycerides","value":"1.250","unit":"mg/dL","status":"high"},
                 {"name":"Calcium","value":"2.345","unit":"mmol/L","status":"normal","low":2.1,"high":2.6},
                 {"name":"TSH","value":"2.345","unit":"mIU/L","status":"normal"}]}""")));
        mockMvc.perform(multipart("/api/blood/scan").file(new org.springframework.mock.web.MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0}))
                        .header(DEVICE, "fd".repeat(32))).andExpect(status().isOk())
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Platelets')].status").value("normal"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Leukocytes')].status").value("normal"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Triglycerides')].value").value("1250"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Triglycerides')].status").value("high"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='Calcium')].value").value("2.345"))
                .andExpect(jsonPath("$.flaggedValues[?(@.name=='TSH')].value").value("2.345"));
    }

    @Test
    void aRepeatedDoseRequestCountsOnce() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        String key = "ba".repeat(32);
        mockMvc.perform(multipart("/api/medicine/scan").param("name", "Ibuprofen").header(DEVICE, key)).andExpect(status().isOk());
        String list = mockMvc.perform(get("/api/medicine").header(DEVICE, key)).andReturn().getResponse().getContentAsString();
        String path = "/api/medicine/" + com.jayway.jsonpath.JsonPath.read(list, "$[0].id") + "/taken";
        String first = mockMvc.perform(post(path).param("requestId", "request-one").header(DEVICE, key)).andReturn().getResponse().getContentAsString();
        mockMvc.perform(post(path).param("requestId", "request-one").header(DEVICE, key)).andExpect(jsonPath("$.recentDoses", hasSize(1)));
        Thread.sleep(5);
        String second = mockMvc.perform(post(path).param("requestId", "request-two").header(DEVICE, key))
                .andExpect(jsonPath("$.recentDoses", hasSize(2))).andReturn().getResponse().getContentAsString();
        String seen = com.jayway.jsonpath.JsonPath.read(second, "$.lastTakenAt");
        mockMvc.perform(delete(path).param("takenAt", seen).header(DEVICE, key)).andExpect(jsonPath("$.recentDoses", hasSize(1)));
        mockMvc.perform(delete(path).param("takenAt", seen).header(DEVICE, key)).andExpect(jsonPath("$.recentDoses", hasSize(1)))
                .andExpect(jsonPath("$.lastTakenAt").value((String) com.jayway.jsonpath.JsonPath.read(first, "$.lastTakenAt")));
        mockMvc.perform(delete(path).header(DEVICE, key)).andExpect(jsonPath("$.recentDoses", hasSize(0)));
    }

    @Test
    void aMarkerTypedTwiceIsCheckedTwice() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"potassium\":[{\"value\":6.9,\"unit\":\"mmol/L\"},{\"value\":4.2,\"unit\":\"mmol/L\"}]}").header(DEVICE, "bd".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues", hasSize(2))).andExpect(jsonPath("$.flaggedValues[0].urgent").value(true));
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "bd".repeat(32))).andExpect(jsonPath("$.nextStep.title").value("Get medical advice today about your potassium"));
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"glucose 8 hr fast\":{\"value\":6.5,\"unit\":\"mmol/L\"}}").header(DEVICE, "bd".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues[0].status").value("high"));
    }

    @Test
    void anAiNormalWithoutAnyRangeIsNotCompared() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(new tools.jackson.databind.ObjectMapper().readTree(
                "{\"summary\":\"Fine\",\"flaggedValues\":[{\"name\":\"MCV\",\"value\":\"75\",\"unit\":\"fL\",\"status\":\"normal\"}]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(new org.springframework.mock.web.MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0}))
                        .header(DEVICE, "be".repeat(32))).andExpect(jsonPath("$.flaggedValues[0].status").value("unknown"));
    }

    @Test
    void aRangeFromAWebSearchIsNeverUsed() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(new tools.jackson.databind.ObjectMapper().readTree(
                "{\"summary\":\"High\",\"flaggedValues\":[{\"name\":\"Ferritin\",\"value\":\"500\",\"unit\":\"ng/mL\",\"status\":\"normal\",\"low\":15,\"high\":300}]}")));
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"ferritin\":{\"value\":500,\"unit\":\"ng/mL\"}}").header(DEVICE, "bf".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues[0].status").value("unknown"))
                .andExpect(jsonPath("$.flaggedValues[0].high").doesNotExist());
    }

    @Test
    void aValueThatIsUrgentInEveryUnitIsUrgentWithoutOne() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"glucose\":25}").header(DEVICE, "ca".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues[0].status").value("unknown")).andExpect(jsonPath("$.flaggedValues[0].urgent").value(true))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("Far outside")));
        mockMvc.perform(get("/api/dashboard").header(DEVICE, "ca".repeat(32))).andExpect(jsonPath("$.healthScore").value(85)).andExpect(jsonPath("$.nextStep.title").value("Get medical advice today about your glucose"));
        mockMvc.perform(multipart("/api/blood/scan").param("values", "{\"glucose\":7}").header(DEVICE, "cb".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues[0].urgent").value(false));
    }

    @Test
    void anAnswerWithoutRecommendationsStillGivesAList() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":null,\"recommendations\":null,\"flaggedValues\":[{\"name\":\"Potassium\",\"value\":\"4.2\",\"unit\":\"mmol/L\",\"status\":\"normal\"}]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "cd".repeat(32)))
                .andExpect(jsonPath("$.recommendations").isArray()).andExpect(jsonPath("$.source").value("GEMINI"))
                .andExpect(jsonPath("$.summary").value("Every value is within a general reference range."));
    }

    @Test
    void theAiNeverChangesATypedUnit() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"flaggedValues\":[{\"name\":\"Hemoglobin\",\"value\":8,\"unit\":\"g/dL\",\"status\":\"low\"}]}")));
        scanBlood("9a", "{\"hemoglobin\":{\"value\":8,\"unit\":\"mmol/L\"}}")
                .andExpect(jsonPath("$.flaggedValues[0].unit").value("mmol/L")).andExpect(jsonPath("$.flaggedValues[0].status").value("unknown"));
    }

    @Test
    void aiTextIsDroppedWhenItsVerdictWasCorrected() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":\"All fine\",\"flaggedValues\":[{\"name\":\"Glucose\",\"value\":\"7.2\",\"unit\":\"mmol/L\",\"status\":\"normal\"}]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "5a".repeat(32)))
                .andExpect(jsonPath("$.flaggedValues[0].status").value("high"))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("Outside a general reference range: glucose")));
    }

    @Test
    void anotherMedicineInThePhotoIsNotSavedUnderTheTypedName() throws Exception {
        String answer = "{\"name\":\"Ibuprofen\",\"purpose\":\"Pain\",\"sameMedicine\":%s}";
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(answer.formatted("false"))));
        mockMvc.perform(multipart("/api/medicine/scan").file(photo()).header(DEVICE, "6a".repeat(32)).param("name", "Paracetamol"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("looks like Ibuprofen")));
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(answer.formatted("true"))));
        mockMvc.perform(multipart("/api/medicine/scan").file(photo()).header(DEVICE, "6a".repeat(32)).param("name", "Nurofen"))
                .andExpect(jsonPath("$.name").value("Nurofen")).andExpect(jsonPath("$.purpose").value("Pain"));
    }

    @Autowired
    private com.healthos.healthos.repository.BloodReportRepository bloodReports;

    @Test
    void aCombinationProductIsNotSavedUnderOneIngredient() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"name\":\"Paracetamol and Codeine\",\"purpose\":\"Pain\",\"sameMedicine\":false}")));
        mockMvc.perform(multipart("/api/medicine/scan").file(photo()).header(DEVICE, "6a".repeat(32)).param("name", "Codeine")).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void anOldReportWithANamelessLineDoesNotBreakChat() throws Exception {
        String key = "7a".repeat(32);
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        mockMvc.perform(multipart("/api/blood/scan").header(DEVICE, key).param("values", "{\"tsh\":\"<0.01\"}")).andExpect(jsonPath("$.flaggedValues[0].status").value("low"));
        var report = bloodReports.findAll().getLast();
        report.setFlaggedJson("[{\"value\":\"7.2\",\"status\":\"unknown\"},{\"name\":null},{\"name\":\"TSH\",\"value\":\"2\",\"status\":\"normal\"}]");
        bloodReports.save(report);
        mockMvc.perform(post("/api/chat").header(DEVICE, key).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"How is my blood?\"}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/blood").header(DEVICE, key)).andExpect(jsonPath("$[0].flaggedValues", hasSize(1)));
    }

    @Test
    void aMedicineNamedOnlyByThePhotoUsesTheBuiltInTable() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree("{\"name\":\"Ibuprofen\"}")));
        mockMvc.perform(multipart("/api/medicine/scan").file(photo()).header(DEVICE, "2a".repeat(32)))
                .andExpect(jsonPath("$.purpose").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Not in the built-in table"))));
    }

    @Test
    void anAiWaterAnswerStillSaysWhatWasNotMeasured() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree("{\"verdict\":\"safe\",\"explanation\":\"Ideal pH.\"}")));
        mockMvc.perform(post("/api/water/check").header(DEVICE, "3a".repeat(32)).contentType(MediaType.APPLICATION_JSON).content("{\"ph\":7.2}"))
                .andExpect(jsonPath("$.explanation").value("Ideal pH. Not measured: TDS, chlorine. These readings cannot detect bacteria, lead or other contaminants."));
    }

    @Test
    void chatsAboutSampleResultsLeaveWithThem() throws Exception {
        String key = "4a".repeat(32);
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, key)).andExpect(status().isNoContent());
        for (int expected : new int[]{0, 2}) {
            mockMvc.perform(post("/api/chat").header(DEVICE, key).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Explain my blood report\"}")).andExpect(status().isOk());
            mockMvc.perform(multipart("/api/medicine/scan").param("name", "Ibuprofen").header(DEVICE, key)).andExpect(status().isOk());
            mockMvc.perform(get("/api/chat").header(DEVICE, key)).andExpect(jsonPath("$", hasSize(expected)));
        }
    }

    private void expectNextStep(String device, String title) throws Exception {
        mockMvc.perform(get("/api/dashboard").header(DEVICE, device.repeat(64)))
                .andExpect(jsonPath("$.nextStep.title").value(org.hamcrest.Matchers.containsString(title)));
    }

    @Test
    void theMostSeriousReadingInAReportCounts() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        scanBlood("7", "{\"glucose\":{\"value\":5,\"unit\":\"mmol/L\"},\"blood sugar\":{\"value\":18,\"unit\":\"mmol/L\"}}");
        expectNextStep("7", "Get medical advice today");
    }

    @Test
    void uncheckedValuesAreNeverAllClear() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        scanBlood("8", "{\"vitamin d\":40}");
        expectNextStep("8", "Check your vitamin D entry");
        scanBlood("8", "{\"vitamin d\":{\"value\":40,\"unit\":\"ng/mL\"},\"ferritin\":30}");
        expectNextStep("8", "values we can't check");
    }

    @Test
    void aWaterProblemStaysUntilTheSameThingIsMeasuredAgain() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        for (String[] step : new String[][]{{"{\"ph\":4}", "Test your water again"}, {"{\"tds\":100}", "Test your water again"},
                {"{\"ph\":7}", "Add your latest blood report"}}) {
            mockMvc.perform(post("/api/water/check").header(DEVICE, "9".repeat(64)).contentType(MediaType.APPLICATION_JSON).content(step[0]))
                    .andExpect(status().isOk());
            expectNextStep("9", step[1]);
        }
    }

    @Test
    void aiTextMustCoverTypedValuesAndOneOddFieldLosesNothing() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"summary\":\"All fine\",\"flaggedValues\":[{\"name\":\"CRP\",\"value\":2,\"unit\":\"mg/L\",\"status\":\"normal\",\"high\":\"<5.0\"},{\"name\":\"TSH\",\"value\":\"2,1\",\"unit\":\"mIU/L\",\"status\":\"normal\"}],\"recommendations\":[]}")));
        mockMvc.perform(multipart("/api/blood/scan").file(photo()).header(DEVICE, "0".repeat(64))
                        .param("values", "{\"glucose\":{\"value\":7.2,\"unit\":\"mmol/L\"}}"))
                .andExpect(jsonPath("$.flaggedValues", hasSize(3)))
                .andExpect(jsonPath("$.source").value("GEMINI"))
                .andExpect(jsonPath("$.flaggedValues[2].value").value("2.1"))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("glucose")));
    }

    private org.springframework.test.web.servlet.ResultActions scanBlood(String device, String values) throws Exception {
        return mockMvc.perform(multipart("/api/blood/scan").param("values", values).header(DEVICE, device.repeat(64 / device.length())))
                .andExpect(status().isOk());
    }

    @Test
    void devicesNeverSeeEachOthersRecords() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        MvcResult created = mockMvc.perform(multipart("/api/medicine/scan").param("name", "aspirin").header(DEVICE, KEY_A))
                .andExpect(status().isOk()).andReturn();
        Object id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/medicine").header(DEVICE, KEY_A)).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/medicine").header(DEVICE, KEY_B)).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(post("/api/medicine/" + id + "/taken").header(DEVICE, KEY_B)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/medicine/" + id).header(DEVICE, KEY_B)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/medicine").header(DEVICE, "short")).andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/me").header(DEVICE, KEY_A)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/medicine").header(DEVICE, KEY_A)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void dosesCanBeLoggedMoreThanOnceAndUndone() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.empty());
        MvcResult created = mockMvc.perform(multipart("/api/medicine/scan").param("name", "Loratadine").header(DEVICE, KEY_D))
                .andReturn();
        Object id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String taken = "/api/medicine/" + id + "/taken";

        mockMvc.perform(post(taken).header(DEVICE, KEY_D)).andExpect(jsonPath("$.recentDoses", hasSize(1)));
        mockMvc.perform(post(taken).header(DEVICE, KEY_D)).andExpect(jsonPath("$.recentDoses", hasSize(2)));
        mockMvc.perform(multipart("/api/medicine/scan").param("name", "loratadine").header(DEVICE, KEY_D))
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.recentDoses", hasSize(2)));
        mockMvc.perform(delete(taken).header(DEVICE, KEY_D)).andExpect(jsonPath("$.recentDoses", hasSize(1)));
        mockMvc.perform(delete(taken).header(DEVICE, KEY_D))
                .andExpect(jsonPath("$.recentDoses", hasSize(0)))
                .andExpect(jsonPath("$.lastTakenAt").doesNotExist());
        mockMvc.perform(delete("/api/medicine/" + id).header(DEVICE, KEY_D)).andExpect(status().isNoContent());
    }

    @Test
    void emptyAccountHasNoScoreAndSampleDataFillsIt() throws Exception {
        mockMvc.perform(get("/api/dashboard").header(DEVICE, KEY_E))
                .andExpect(jsonPath("$.hasData").value(false))
                .andExpect(jsonPath("$.nextStep.action").value("medicine"));
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, KEY_E)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/dashboard").header(DEVICE, KEY_E))
                .andExpect(jsonPath("$.hasData").value(true))
                .andExpect(jsonPath("$.healthScore").value(85))
                .andExpect(jsonPath("$.scoreFactors[0].label").value("Glucose is high"))
                .andExpect(jsonPath("$.nextStep.action").value("summary"));
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, KEY_E)).andExpect(status().isConflict());
    }

    @Test
    void chatStillAnswersFromTheLogWithoutAi() throws Exception {
        when(exaService.chatReply(anyString())).thenReturn("");
        mockMvc.perform(post("/api/me/sample-data").header(DEVICE, KEY_F)).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/chat").header(DEVICE, KEY_F).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"How is my blood?\"}"))
                .andExpect(jsonPath("$.fallback").value(true))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("Glucose 6.1 mmol/L: above")));
        mockMvc.perform(delete("/api/chat").header(DEVICE, KEY_F)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/chat").header(DEVICE, KEY_F)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void emergenciesSkipTheAi() throws Exception {
        mockMvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"I have chest pain, should I take aspirin?\"}"))
                .andExpect(jsonPath("$.source").value("SAFETY"))
                .andExpect(jsonPath("$.content").value(org.hamcrest.Matchers.containsString("112")));
        org.mockito.Mockito.verify(exaService, org.mockito.Mockito.never()).chatReply(anyString());
    }

    @Test
    void longAiTextIsShortenedInsteadOfFailing() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"purpose\":\"x\",\"dose\":\"" + "d".repeat(900) + "\"}")));
        mockMvc.perform(multipart("/api/medicine/scan").param("name", "n".repeat(400))).andExpect(status().isOk());
    }

    @Test
    void badIdIsAClientError() throws Exception {
        mockMvc.perform(delete("/api/water/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void waterPhotoUsesVisionAiOpinion() throws Exception {
        when(geminiService.generateJson(anyString(), any(), any())).thenReturn(
                Optional.of(objectMapper.readTree(
                        "{\"verdict\":\"caution\",\"triggeredBy\":\"cloudiness\",\"explanation\":\"Looks cloudy; treat this as a visual impression only.\"}"
                ))
        );
        mockMvc.perform(multipart("/api/water/check")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "image", "water.jpg", "image/jpeg", new byte[] {1, 2, 3})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("GEMINI"))
                .andExpect(jsonPath("$.fallback").value(false))
                .andExpect(jsonPath("$.explanation").value("Looks cloudy; treat this as a visual impression only."));
    }

    @Test
    void waterRejectsOutOfRangePh() throws Exception {
        mockMvc.perform(post("/api/water/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ph\":99,\"tds\":120,\"chlorine\":0.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("validation_error"));
    }

    @Test
    void chatPostUsesExaAndGetReturnsHistory() throws Exception {
        when(exaService.chatReply(anyString())).thenReturn("Review today's log with a clinician if anything looks off.");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What should I pay attention to today?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("EXA"))
                .andExpect(jsonPath("$.fallback").value(false))
                .andExpect(jsonPath("$.role").value("ASSISTANT"));

        mockMvc.perform(get("/api/chat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(org.hamcrest.Matchers.greaterThanOrEqualTo(2))));
    }

    @Test
    void chatRejectsBlankMessage() throws Exception {
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dashboardReturnsScore() throws Exception {
        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthScore").exists())
                .andExpect(jsonPath("$.disclaimer").exists());
    }

    @Test
    void unknownPathIsNotFound() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
    }

    @Test
    void aListOrNullInAnAiAnswerDoesNotStopAMedicineFromBeingSaved() throws Exception {
        when(exaService.generateJson(anyString())).thenReturn(Optional.of(objectMapper.readTree(
                "{\"name\":\"Listofen\",\"purpose\":[\"pain relief\",\"fever\"],\"dose\":null,\"frequency\":{\"a\":1},\"explanation\":\"A painkiller.\"}")));
        mockMvc.perform(multipart("/api/medicine/scan").param("name", "Listofen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("EXA"))
                .andExpect(jsonPath("$.dose").value("Follow the pack or a pharmacist"))
                .andExpect(jsonPath("$.frequency").value("As labelled"))
                .andExpect(jsonPath("$.explanation").value("A painkiller."));
    }
}
