package com.healthos.healthos.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiBudgetTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    @Test
    void stopsAtBothLimitsAndResetsTheNextDay() {
        AiBudget budget = new AiBudget(null, 2, 9, 3, "", false);
        assertTrue(budget.spend(1L, null, TODAY));
        assertTrue(budget.spend(1L, null, TODAY));
        assertFalse(budget.spend(1L, null, TODAY), "one person's limit");
        assertTrue(budget.spend(2L, null, TODAY));
        assertFalse(budget.spend(3L, null, TODAY), "everyone's limit");
        assertTrue(budget.spend(1L, null, TODAY.plusDays(1)));
    }

    @Test
    void oneAddressCannotUseUpEveryonesCalls() {
        AiBudget budget = new AiBudget(null, 2, 3, 100, "X-Real", true);
        for (long key = 1; key <= 3; key++) {
            assertTrue(budget.spend(key, "1.2.3.4", TODAY));
        }
        assertFalse(budget.spend(4L, "1.2.3.4", TODAY), "a new key does not help");
        assertTrue(budget.spend(4L, "5.6.7.8", TODAY));
        assertEquals(AiBudget.network("2001:db8:1:2::1"), AiBudget.network("2001:db8:1:2:ffff::9"));
        assertNotEquals(AiBudget.network("2001:db8:1:2::1"), AiBudget.network("2001:db8:1:3::1"));
        assertEquals("1.2.3.4", AiBudget.network(" 1.2.3.4 "));
        assertNull(AiBudget.network(""));
    }
}
