package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Date;

/**
 * FITTMM Android – visitor counts (same rule as the website)
 * TC-A23  A visit is sent once a day, and once more the first time that day someone signs in
 * TC-A24  Days are counted in UTC like the API, and saved as "day:in" or "day:out"
 */
public class VisitRuleTest {

    @Test
    public void onceADayPlusOnceSignedIn() {
        assertTrue(VisitRule.isDue(null, "2026-12-07", false));
        assertTrue(VisitRule.isDue("", "2026-12-07", true));
        assertFalse(VisitRule.isDue("2026-12-07:out", "2026-12-07", false));
        assertTrue(VisitRule.isDue("2026-12-07:out", "2026-12-07", true));
        assertFalse(VisitRule.isDue("2026-12-07:in", "2026-12-07", true));
        assertFalse(VisitRule.isDue("2026-12-07:in", "2026-12-07", false));
        assertTrue(VisitRule.isDue("2026-12-06:in", "2026-12-07", false));
        // Something unreadable saved by mistake just means "send one"
        assertTrue(VisitRule.isDue("garbage", "2026-12-07", false));
    }

    @Test
    public void utcDaysAndSavedKeys() {
        // 2026-12-07 23:59 in California is already Dec 8 in UTC
        long lateEveningPacific = 1796716740000L;
        assertEquals("2026-12-08", VisitRule.utcDay(new Date(lateEveningPacific)));
        assertEquals("2026-12-08:in", VisitRule.key("2026-12-08", true));
        assertEquals("2026-12-08:out", VisitRule.key("2026-12-08", false));
    }
}
