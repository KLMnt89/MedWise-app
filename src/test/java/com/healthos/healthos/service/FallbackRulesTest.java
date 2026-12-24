package com.healthos.healthos.service;

import com.healthos.healthos.dto.FlaggedValue;
import com.healthos.healthos.dto.LabValue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FallbackRulesTest {

    private final FallbackRules rules = new FallbackRules(new LabRanges());

    @Test
    void knownMedicineIsLookedUp() {
        FallbackRules.MedicineFallback result = rules.medicine("Ibuprofen 200mg");
        assertTrue(result.purpose().toLowerCase().contains("pain"));
        assertTrue(result.explanation().contains("not a prescription check"));
    }

    @Test
    void unknownMedicineDoesNotInventADose() {
        FallbackRules.MedicineFallback result = rules.medicine("Zorvexilon");
        assertTrue(result.dose().toLowerCase().contains("do not guess"));
    }

    @Test
    void missingOrPartialNameIsNotGuessed() {
        assertEquals("Unknown medicine", rules.medicine("").name());
        assertTrue(rules.medicine("a").purpose().startsWith("Not in the built-in table"));
    }

    @Test
    void underscoredMarkersFindTheirRange() {
        FallbackRules.BloodFallback result = blood("vitamin_d", 18.0, null);
        assertEquals("low", result.flaggedValues().getFirst().status());
    }

    @Test
    void hba1cIsNotReadAsHemoglobin() {
        FlaggedValue value = blood("hemoglobin_a1c", 5.4, null).flaggedValues().getFirst();
        assertEquals("normal", value.status());
        assertEquals("%", value.unit());
    }

    @Test
    void longNamesForHba1cAreNotLowHemoglobin() {
        for (String name : List.of("glycated hemoglobin", "Glycosylated haemoglobin", "glycohemoglobin")) {
            FlaggedValue value = blood(name, 5.5, null).flaggedValues().getFirst();
            assertEquals("normal", value.status(), name);
            assertFalse(value.needsAdviceToday(), name);
        }
        assertEquals("unknown", blood("hemoglobin_a2", 2.5, null).flaggedValues().getFirst().status());
    }

    @Test
    void criticalPhotoValuesAreCaughtHoweverTheAiWritesThem() {
        LabRanges ranges = new LabRanges();
        for (String[] read : new String[][]{{"6.8", null}, {"6.8 mmol/L", null}, {"6,8", "mmol/L"}, {">6.8", "mmol/L"}}) {
            FlaggedValue value = new FlaggedValue("Potassium", read[0], "high", null, read[1], null, null, null);
            assertTrue(ranges.fromReport(value).needsAdviceToday(), read[0]);
        }
        FlaggedValue glucose = new FlaggedValue("Glucose", "1,200", "high", null, "mg/dL", null, null, null);
        assertEquals("1200", ranges.fromReport(glucose).value());
        FlaggedValue unreadable = new FlaggedValue("Potassium", "?", "unknown", null, null, null, null, null);
        assertEquals(unreadable, ranges.fromReport(unreadable));
    }

    @Test
    void publishedLimitsAreOnTheRightSide() {
        Object[][] cases = {
                {"glucose", 5.5, "mmol/L", "normal"}, {"glucose", 5.6, "mmol/L", "high"},
                {"glucose", 99.0, "mg/dL", "normal"}, {"glucose", 100.0, "mg/dL", "high"},
                {"hba1c", 5.6, "%", "normal"}, {"hba1c", 5.7, "%", "high"}, {"hba1c", 39.0, "mmol/mol", "high"},
                {"ldl", 129.0, "mg/dL", "normal"}, {"ldl", 130.0, "mg/dL", "high"},
                {"cholesterol", 199.0, "mg/dL", "normal"}, {"cholesterol", 200.0, "mg/dL", "high"},
                {"triglycerides", 149.0, "mg/dL", "normal"}, {"triglycerides", 1.7, "mmol/L", "high"},
                {"hdl", 40.0, "mg/dL", "normal"}, {"hdl", 39.0, "mg/dL", "low"}};
        for (Object[] c : cases) {
            assertEquals(c[3], blood((String) c[0], (Double) c[1], (String) c[2]).flaggedValues().getFirst().status(), c[0] + " " + c[1]);
        }
        assertTrue(blood("potassium", 6.0, null).flaggedValues().getFirst().needsAdviceToday());
        assertFalse(blood("potassium", 5.9, null).flaggedValues().getFirst().needsAdviceToday());
    }

    @Test
    void valuesNormalForOnlyOneSexSaySo() {
        assertTrue(blood("hemoglobin", 12.5, "g/dL").flaggedValues().getFirst().note().contains("low for a man"));
        assertTrue(blood("hemoglobin", 165, "g/L").flaggedValues().getFirst().note().contains("high for a woman"));
        assertFalse(blood("hemoglobin", 14.5, "g/dL").flaggedValues().getFirst().note().contains("for a"));
        assertTrue(blood("hdl", 45, "mg/dL").flaggedValues().getFirst().note().contains("low for a woman"));
    }

    @Test
    void bottledOrFilteredWaterIsNotAProblem() {
        assertEquals("safe", rules.water(7.0, 20.0, 0.0).verdict());
        assertEquals("caution", rules.water(7.0, 501.0, null).verdict());
        assertEquals("caution", rules.water(7.0, null, 4.5).verdict());
    }

    @Test
    void photoNumbersArePlainAndNeverGuessed() {
        String[][] cases = {{"TSH", "2,345", "mIU/L", "2.345"}, {"Triglycerides", "1,200", "mg/dL", "1200"},
                {"Triglycerides", "1.250,5", "mg/dL", "1250.5"}, {"LDL", "2,9 mmol/L", null, "2.9"},
                {"Triglycerides", "1,200", null, "1,200"}, {"Platelets", "250,000", null, "250,000"}};
        for (String[] c : cases) {
            assertEquals(c[3], new LabRanges().fromReport(new FlaggedValue(c[0], c[1], "normal", null, c[2], null, null, null)).value(), c[1]);
        }
        assertEquals("unknown", blood("triglycerides", 1.25, "mg/dL").flaggedValues().getFirst().status());
    }

    private static FlaggedValue read(String name, String value, String unit, String status, Double low, Double high) {
        return new LabRanges().fromReport(new FlaggedValue(name, value, status, "", unit, low, high, null));
    }

    @Test
    void aPhotoValueIsJudgedByItsOwnNumbers() {
        assertEquals("high", read("glucose", "9.0", "mmol/L", "normal", 3.9, 5.5).status());
        assertEquals("high", read("glucose", "9.0", "mmol/L", "normal", null, null).status());
        assertEquals("normal", read("ferritin", "30", "ng/mL", "low", 15.0, 150.0).status());
        assertEquals("high", read("ldl", "3.1", "mmol/L", "high", null, null).status(), "the lab's own flag stays");
        assertEquals("unknown", read("ferritin", "30", "ng/mL", "unknown", 15.0, 150.0).status(), "unclear is never made normal");
        assertEquals("unknown", read("crp", "<5", "mg/L", "normal", null, 3.0).status());
        assertEquals("normal", read("crp", "<1", "mg/L", "normal", null, 3.0).status());
        assertEquals("normal", read("nitrite", "negative", null, "normal", null, null).status());
        assertEquals("mg/dL", read("ldl", "100", "mg/dl", "normal", null, null).unit());
    }

    @Test
    void aLimitIsOnlyJudgedWhenItProvesSomething() {
        Object[][] cases = {{"tsh", 0.01, "mIU/L", "<", "low"}, {"potassium", 7.0, "mmol/L", ">", "high"}, {"ldl", 3.0, "mmol/L", "<", "normal"},
                {"tsh", 3.0, "mIU/L", "<", "unknown"}, {"ldl", 1.0, "mmol/L", ">", "unknown"}, {"hdl", 2.0, "mmol/L", ">", "normal"}};
        for (Object[] c : cases) {
            FlaggedValue result = rules.blood(List.of(new LabValue((String) c[0], (double) c[1], (String) c[2], (String) c[3]))).flaggedValues().getFirst();
            assertEquals(c[4], result.status(), c[0] + " " + c[3] + c[1]);
            assertEquals("potassium".equals(c[0]), result.needsAdviceToday(), c[0] + " " + c[3] + c[1]);
        }
    }

    @Test
    void namesAndUnitsAsLabsWriteThem() {
        Object[][] urgent = {{"Hemoglobin concentration", 6.5, "g/dL"}, {"Hemoglobin", 6.5, "gm/dL"}, {"Hb", 6.5, "g%"}, {"serum hb", 6.5, "g/dL"},
                {"Hb%", 6.5, "g/dL"}, {"H\u00e4moglobin", 6.5, "g/dL"}, {"FBS", 20, "mmol/L"}, {"RBS", 400, "mg/100ml"}, {"K", 6.8, "mmol/L"}, {"K+", 6.8, "mEq/L"}, {"serum na", 120, "mmol/L"}};
        for (Object[] c : urgent) {
            assertTrue(blood((String) c[0], ((Number) c[1]).doubleValue(), (String) c[2]).flaggedValues().getFirst().needsAdviceToday(), c[0] + " " + c[2]);
        }
        for (String other : new String[]{"vitamin k", "hb f", "hb a2", "hdl ratio", "urinary k"}) {
            assertEquals("unknown", blood(other, 6.8, "mmol/L").flaggedValues().getFirst().status(), other);
        }
        assertEquals(LabRanges.key("rbs"), LabRanges.key("glucose 2h"));
        assertEquals("unknown", read("glucose", "9", "furlongs", "normal", null, null).status(), "normal needs a range behind it");
        assertEquals("normal", read("glucose", "9", "furlongs", "normal", 5.0, 10.0).status());
    }

    @Test
    void signsAndGroupingFromAPhotoNeverHideAProblem() {
        for (String value : new String[]{"≥6.5", ">=6.5", "~6.5", "+6.5"}) {
            assertTrue(read("Potassium", value, "mmol/L", "normal", 3.5, 5.1).needsAdviceToday(), value);
        }
        assertEquals("high", read("WBC", "16,500", "/uL", "normal", 4000.0, 11000.0).status());
        assertEquals("low", read("Platelets", "50,000", "/uL", "normal", 150000.0, 400000.0).status());
        assertEquals("unknown", read("WBC", "16,500", null, "normal", null, null).status());
        assertEquals("unknown", read("WBC", "6..5", null, "normal", 4.0, 11.0).status());
        assertEquals("120/80", read("Blood pressure", "120/80", "mmHg", "normal", null, null).value());
        assertEquals("unknown", blood("hemoglobin", 135, "g/dL").flaggedValues().getFirst().status());
        assertTrue(blood("glucose", 45, "mmol/L").flaggedValues().getFirst().needsAdviceToday());
    }

    @Test
    void labFlagsNextToANumberDoNotHideAnUrgentValue() {
        for (String value : new String[]{"6.8 H", "6.8H", "H 6.8", "6.8 (H)", "6.8*", "6.8 mmol/L HH", "6.8 [3.5-5.1]", "6.8 ↑"}) {
            FlaggedValue result = read("Potassium", value, null, "high", null, null);
            assertTrue(result.needsAdviceToday(), value);
            assertEquals("6.8", result.value(), value);
            assertEquals("mmol/L", result.unit(), value);
        }
    }

    @Test
    void otherTestsAreNotJudgedAsTheBloodMarker() {
        for (String name : new String[]{"urinary sodium", "urinary_potassium", "nonhdl", "hemoglobin f", "sodium bicarbonate", "tsh receptor antibody", "egfr_creatinine", "creatinine kinase"}) {
            assertEquals("unknown", blood(name, 40, "mmol/L").flaggedValues().getFirst().status(), name);
        }
        assertFalse(LabRanges.key("hemoglobin F").equals(LabRanges.key("hemoglobin")));
    }

    @Test
    void nonFastingWordingIsUnderstood() {
        for (String name : new String[]{"non-fasting glucose", "nonfasting glucose", "glucose not fasting", "glucose 1h", "glucose_90_min"}) {
            assertEquals("normal", blood(name, 7.2, "mmol/L").flaggedValues().getFirst().status(), name);
        }
        assertEquals("high", blood("glucose 8h fasting", 7.2, "mmol/L").flaggedValues().getFirst().status());
    }

    @Test
    void glucoseAfterAMealIsAnotherTestButStillUrgentWhenExtreme() {
        assertEquals("normal", blood("glucose_2h", 7, "mmol/L").flaggedValues().getFirst().status());
        assertEquals("high", blood("random blood sugar", 7.8, "mmol/L").flaggedValues().getFirst().status());
        assertTrue(blood("glucose 2 hours", 18, "mmol/L").flaggedValues().getFirst().needsAdviceToday());
        assertFalse(LabRanges.key("glucose_2h").equals(LabRanges.key("glucose")));
        assertEquals(LabRanges.key("fasting glucose"), LabRanges.key("glucose"));
    }

    @Test
    void spellingsOfOneMarkerShareAKey() {
        assertEquals(LabRanges.key("ldl"), LabRanges.key("LDL Cholesterol"));
        assertEquals(LabRanges.key("vitamin_d"), LabRanges.key("25-OH Vitamin D"));
        assertFalse(LabRanges.key("ldl").equals(LabRanges.key("cholesterol")));
    }

    @Test
    void unknownMarkerIsNotReportedAsOutsideOrNormal() {
        FallbackRules.BloodFallback result = blood("ferritin", 30.0, null);
        assertEquals("unknown", result.flaggedValues().getFirst().status());
        assertTrue(result.summary().contains("No value was found outside"));
        assertTrue(result.recommendations().getFirst().contains("could not be compared"));
    }

    @Test
    void highGlucoseIsFlagged() {
        FallbackRules.BloodFallback result = blood("glucose", 8.1, null);
        assertFalse(result.flaggedValues().isEmpty());
        FlaggedValue flagged = result.flaggedValues().getFirst();
        assertEquals("high", flagged.status());
    }

    @Test
    void waterCautionWhenPhIsLow() {
        FallbackRules.WaterFallback result = rules.water(5.0, 120.0, 0.5);
        assertEquals("caution", result.verdict());
        assertTrue(result.triggeredBy().contains("pH"));
    }

    @Test
    void waterSafeInGeneralWindow() {
        FallbackRules.WaterFallback result = rules.water(7.2, 120.0, 0.5);
        assertEquals("safe", result.verdict());
    }

    @Test
    void highCreatinineIsNeverReportedAsLow() {
        assertEquals("high", status("creatinine", 2.5, null));
        assertEquals("high", status("creatinine", 2.5, "mg/dL"));
        assertEquals("normal", status("creatinine", 80, null));
    }

    @Test
    void ambiguousNumberAsksForTheUnitInsteadOfGuessing() {
        FlaggedValue bare = blood("glucose", 25, null).flaggedValues().getFirst();
        assertEquals("unknown", bare.status());
        assertTrue(bare.note().contains("mmol/L or mg/dL"));
        assertEquals("high", status("glucose", 25, "mmol/L"));
        assertEquals("low", status("glucose", 25, "mg/dL"));
        assertEquals("unknown", status("vitamin_d", 30, null));
        assertEquals("normal", status("vitamin_d", 30, "ng/mL"));
        assertEquals("low", status("vitamin_d", 30, "nmol/L"));
    }

    @Test
    void hdlIsJudgedOnItsOwnAndLowIsTheProblem() {
        assertEquals("low", status("HDL cholesterol", 0.8, "mmol/L"));
        assertEquals("normal", status("HDL cholesterol", 2.1, "mmol/L"));
        assertEquals("high", status("LDL", 4.2, "mmol/L"));
    }

    @Test
    void similarlyNamedTestsAreNotMixedUp() {
        for (String name : new String[] {"creatinine clearance", "urine glucose", "chol/hdl ratio",
                "mean corpuscular hemoglobin", "non-HDL cholesterol"}) {
            assertEquals("unknown", status(name, 5, null), name);
        }
    }

    @Test
    void farOutsideTheRangeAsksForAdviceToday() {
        assertTrue(blood("glucose", 25, "mmol/L").recommendations().getFirst().contains("today"));
        assertTrue(blood("glucose", 25, "mg/dL").flaggedValues().getFirst().needsAdviceToday());
        assertTrue(blood("potassium", 6.4, null).flaggedValues().getFirst().needsAdviceToday());
        assertFalse(blood("glucose", 7.2, "mmol/L").flaggedValues().getFirst().needsAdviceToday());
    }

    @Test
    void unitSpellingDoesNotMatter() {
        assertEquals("normal", status("creatinine", 80, "umol/l"));
        assertEquals("normal", status("creatinine", 80, "μmol / L"));
        assertEquals("normal", status("tsh", 2, "uIU/mL"));
        assertEquals("unknown", status("glucose", 5, "bananas"));
    }

    @Test
    void waterJudgesOnlyWhatWasMeasured() {
        FallbackRules.WaterFallback result = rules.water(7.2, null, null);
        assertEquals("safe", result.verdict());
        assertTrue(result.explanation().contains("Not measured: TDS, chlorine"));
    }

    private FallbackRules.BloodFallback blood(String name, double value, String unit) {
        return rules.blood(List.of(new LabValue(name, value, unit)));
    }

    private String status(String name, double value, String unit) {
        return blood(name, value, unit).flaggedValues().getFirst().status();
    }

    /** However a lab prints it, a photographed number must get the same verdict as the same number typed. */
    @Test
    void everyPrintedFormGetsTheVerdictOfThePlainNumber() {
        Object[][] markers = {{"Glucose", "mmol/L", 0.1, 30.0}, {"Potassium", "mmol/L", 1.5, 9.0}, {"Sodium", "mmol/L", 100.0, 180.0},
                {"Hemoglobin", "g/dL", 4.0, 22.0}, {"LDL", "mg/dL", 20.0, 400.0}, {"TSH", "mIU/L", 0.1, 60.0}, {"Creatinine", "mg/dL", 0.2, 12.0}};
        String[] forms = {"%s", "%s H", "%sL", "H %s", "%s (H)", "%s*", "*%s", "%s %u", "%s%u", "%s %u HH", "%s %u (L)", "%s [1.0-2.0]", "%s %u [1.0 - 2.0]", "%s high"};
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 40_000; i++) {
            Object[] marker = markers[random.nextInt(markers.length)];
            String name = (String) marker[0];
            String unit = (String) marker[1];
            double number = Math.round(((double) marker[2] + random.nextDouble() * ((double) marker[3] - (double) marker[2])) * 10) / 10.0;
            String form = forms[random.nextInt(forms.length)];
            String digits = LabRanges.format(number);
            String printed = form.replace("%s", random.nextBoolean() ? digits : digits.replace('.', ',')).replace("%u", unit);
            FlaggedValue typed = blood(name, number, unit).flaggedValues().getFirst();
            FlaggedValue photo = read(name, printed, unit, "normal", null, null);
            String what = name + " \"" + printed + "\"";
            assertEquals(digits, photo.value(), what);
            assertEquals(unit, photo.unit(), what);
            assertEquals(typed.needsAdviceToday(), photo.needsAdviceToday(), what);
            if (!"unknown".equals(typed.status())) {
                assertEquals(typed.status(), photo.status(), what);
            }
        }
    }

    @Test
    void anythingUnderAPublishedLimitIsInRange() {
        Object[][] cases = {{"glucose", 5.55, 5.6, "mmol/L"}, {"glucose", 99.5, 100.0, "mg/dL"}, {"triglycerides", 1.65, 1.7, "mmol/L"}, {"cholesterol", 5.15, 5.2, "mmol/L"},
                {"ldl", 3.35, 3.4, "mmol/L"}, {"hba1c", 5.65, 5.7, "%"}, {"glucose 2h", 7.75, 7.8, "mmol/L"}};
        for (Object[] c : cases) {
            assertEquals("normal", new LabRanges().judge(new LabValue((String) c[0], (Double) c[1], (String) c[3], "")).status(), c[0] + " " + c[1]);
            assertEquals("high", new LabRanges().judge(new LabValue((String) c[0], (Double) c[2], (String) c[3], "")).status(), c[0] + " " + c[2]);
        }
    }

    @Test
    void aResultThatIsNotOneNumberIsKeptAsWritten() {
        for (String value : new String[]{"1:320", "<1:40", "10^5", "10*5", "3+", "negative"}) {
            assertEquals(value, read("ANA titer", value, null, "high", null, null).value());
            assertFalse(LabRanges.needsUnit(new FlaggedValue("Glucose", value, "unknown", "", null, null, null, null)), value);
        }
        assertEquals("6.8", read("Potassium", "6.8+", "mmol/L", "high", 3.5, 5.1).value());
        assertEquals("4.5", read("WBC", "4.5 x10^9/L", null, "high", null, null).value());
        assertTrue(LabRanges.needsUnit(new FlaggedValue("Glucose", "7", "unknown", "", null, null, null, null)));
    }

    @Test
    void aUrineResultIsNotAnEmergencyButAMisreadRangeHidesNothing() {
        assertFalse(read("Glucose", "0", "mmol/L", "normal", 0.0, 0.8).needsAdviceToday());
        assertFalse(read("Potassium", "45", "mmol/L", "normal", 25.0, 125.0).needsAdviceToday());
        assertFalse(read("Sodium", "60", "mmol/L", "normal", 40.0, 220.0).needsAdviceToday());
        assertEquals("unknown", read("Sodium", "60", "mmol/L", "normal", 40.0, 220.0).status());
        assertTrue(read("Potassium", "6.8", "mmol/L", "normal", 3.5, 7.1).needsAdviceToday());
        assertTrue(read("Potassium", "6.8", "mmol/L", "normal", 3.5, 5.1).needsAdviceToday());
        assertTrue(read("Potassium", "6.8", "mmol/L", "normal", null, null).needsAdviceToday());
    }
}
