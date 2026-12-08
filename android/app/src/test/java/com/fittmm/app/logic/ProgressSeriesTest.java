package com.fittmm.app.logic;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.fittmm.app.data.SessionEntry;
import com.fittmm.app.data.WorkoutSession;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.TimeZone;

/**
 * FITTMM Android – the homepage's "My progress" chart (same as the website)
 * TC-A21  Every day in the range is on the chart, oldest first, ending today
 * TC-A22  The three exercises with the most volume get a line; other days, bodyweight sets and other names don't count
 */
public class ProgressSeriesTest {
    private static final TimeZone LA = TimeZone.getTimeZone("America/Los_Angeles");

    private static Calendar today() {
        Calendar today = Calendar.getInstance(LA);
        today.clear();
        today.set(2026, Calendar.DECEMBER, 7);
        return today;
    }

    private static WorkoutSession on(String day, SessionEntry... entries) {
        WorkoutSession s = new WorkoutSession();
        s.localDate = day;
        s.entries.addAll(Arrays.asList(entries));
        return s;
    }

    private static SessionEntry sets(String name, int sets, int reps, double weight) {
        SessionEntry e = new SessionEntry();
        e.name = name;
        e.sets = sets;
        e.reps = reps;
        e.weightLbs = weight;
        return e;
    }

    @Test
    public void everyDayInTheRange() {
        ProgressSeries.Chart chart = ProgressSeries.build(Collections.emptyList(), 10, today(), LA);
        assertEquals(10, chart.days.size());
        assertEquals("2026-11-28", chart.days.get(0));
        assertEquals("2026-12-07", chart.days.get(9));
        assertFalse(chart.hasData());
    }

    @Test
    public void topThreeLines() {
        ProgressSeries.Chart chart = ProgressSeries.build(Arrays.asList(
                on("2026-12-07", sets("Squats", 3, 5, 200), sets("Bench", 3, 5, 100), sets("Push-ups", 3, 20, 0)),
                on("2026-12-06", sets("squats", 1, 5, 200), sets("Curl", 3, 10, 20), sets("Row", 3, 10, 50)),
                on("2026-12-07", sets("Bench", 1, 5, 100)),
                // A day before the range starts doesn't count
                on("2026-11-27", sets("Curl", 10, 10, 100))
        ), 10, today(), LA);

        assertEquals(3, chart.lines.size());
        assertEquals("Squats", chart.lines.get(0).name);
        assertEquals("Bench", chart.lines.get(1).name);
        assertEquals("Row", chart.lines.get(2).name);

        double[] squats = new double[10];
        squats[8] = 1000;
        squats[9] = 3000;
        assertArrayEquals(squats, chart.lines.get(0).values, 0.001);
        assertEquals(2000, chart.lines.get(1).values[9], 0.001);
    }
}
