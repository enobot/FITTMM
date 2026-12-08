package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.fittmm.app.data.WeightEntry;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * FITTMM Android – the homepage's Body card (same as the website)
 * TC-A19  Goal progress counts from the first weigh-in shown, and the wrong way counts as none
 * TC-A20  The trend line uses the newest weigh-ins, drawn oldest first
 */
public class BodyTrendTest {

    @Test
    public void goalProgress() {
        BodyTrend.Goal halfway = BodyTrend.goal(155, 150.0, 160);
        assertEquals(0.5, halfway.share, 0.0001);
        assertEquals(5.0, halfway.leftLbs, 0.0001);
        assertFalse(halfway.reached());

        BodyTrend.Goal gaining = BodyTrend.goal(130, 140.0, 120);
        assertEquals(0.5, gaining.share, 0.0001);

        BodyTrend.Goal wrongWay = BodyTrend.goal(162, 150.0, 160);
        assertEquals(0.0, wrongWay.share, 0.0001);
        assertEquals(12.0, wrongWay.leftLbs, 0.0001);

        BodyTrend.Goal there = BodyTrend.goal(150, 150.0, 160);
        assertEquals(1.0, there.share, 0.0001);
        assertTrue(there.reached());

        BodyTrend.Goal past = BodyTrend.goal(148, 150.0, 160);
        assertEquals(1.0, past.share, 0.0001);

        // No earlier weigh-in: the current weight is the start, so nothing is done yet
        assertEquals(0.0, BodyTrend.goal(155, 150.0, 0).share, 0.0001);

        assertNull(BodyTrend.goal(155, null, 160));
        assertNull(BodyTrend.goal(0, 150.0, 160));
    }

    private static WeightEntry entry(String day, double weight) {
        WeightEntry e = new WeightEntry();
        e.recordedOn = day;
        e.weight = weight;
        return e;
    }

    @Test
    public void recentWeighIns() {
        List<WeightEntry> newestFirst = Arrays.asList(
                entry("2026-12-05", 150), entry("2026-12-04", 151), entry("2026-12-03", 152),
                entry("2026-12-02", 153), entry("2026-12-01", 154));
        List<WeightEntry> shown = BodyTrend.recent(newestFirst, 3);
        assertEquals(3, shown.size());
        assertEquals("2026-12-03", shown.get(0).recordedOn);
        assertEquals("2026-12-05", shown.get(2).recordedOn);
        assertEquals(5, BodyTrend.recent(newestFirst, 12).size());
        assertTrue(BodyTrend.recent(new ArrayList<>(), 12).isEmpty());
    }
}
