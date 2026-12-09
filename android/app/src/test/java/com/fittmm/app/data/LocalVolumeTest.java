package com.fittmm.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * FITTMM Android – volume math on the phone (LocalVolume, a port of backend/core/volume.py)
 * TC-V01  A UTC time lands on the user's own day; local_date wins (server TC21)
 * TC-V02  Days and Sunday-start weeks count right, with no java.time
 * TC-V03  Epley's estimated one-rep max
 * TC-V04  A session with no sets isn't a workout; bad numbers count as zero
 * TC-V05  This week and last week count even outside the chosen range
 */
public class LocalVolumeTest {
    private static long day(String iso) {
        return LocalVolume.dayNumber(iso);
    }

    @Test
    public void sessionDay_shiftsUtcByTheUsersOffset() throws Exception {
        // 03:30 UTC on Oct 28 is 8:30 pm on Oct 27 in California (UTC-7, offset 420)
        JSONObject payload = new JSONObject().put("date", "2026-10-28T03:30:00.000Z");
        assertEquals(Long.valueOf(day("2026-10-27")), LocalVolume.sessionDay(payload, null, 420));
        assertEquals(Long.valueOf(day("2026-10-28")), LocalVolume.sessionDay(payload, null, 0));
        // East of UTC (offset -600) it's already the next morning
        assertEquals(Long.valueOf(day("2026-10-28")), LocalVolume.sessionDay(payload, null, -600));
        payload.put("local_date", "2026-10-20");
        assertEquals(Long.valueOf(day("2026-10-20")), LocalVolume.sessionDay(payload, null, 420));
        // No date at all falls back to when it was logged; nothing usable means no day
        assertEquals(Long.valueOf(day("2026-10-25")),
                LocalVolume.sessionDay(new JSONObject(), "2026-10-25T12:00:00.000Z", 0));
        assertNull(LocalVolume.sessionDay(new JSONObject().put("local_date", "2026-13-40"), null, 0));
    }

    @Test
    public void days_andWeeksStartingSunday() {
        assertEquals(Long.valueOf(0), LocalVolume.dayNumber("1970-01-01"));
        assertEquals("2026-12-08", LocalVolume.isoDay(day("2026-12-08")));
        assertEquals("2024-02-29", LocalVolume.isoDay(day("2024-02-28") + 1));
        assertNull(LocalVolume.dayNumber("2026-02-30"));
        assertNull(LocalVolume.dayNumber("soon"));
        // 2026-12-06 is a Sunday
        assertEquals(day("2026-12-06"), LocalVolume.weekStart(day("2026-12-06")));
        assertEquals(day("2026-12-06"), LocalVolume.weekStart(day("2026-12-08")));
        assertEquals(day("2026-12-06"), LocalVolume.weekStart(day("2026-12-12")));
        assertEquals(day("2026-12-13"), LocalVolume.weekStart(day("2026-12-13")));
        // Before 1970 the math still floors the right way
        assertEquals(day("1969-12-28"), LocalVolume.weekStart(day("1969-12-31")));
    }

    @Test
    public void estimatedOneRepMax_epley() {
        assertEquals(100, LocalVolume.estimatedOneRepMax(100, 1), 0.0001);
        assertEquals(0, LocalVolume.estimatedOneRepMax(100, 0), 0.0001);
        assertEquals(0, LocalVolume.estimatedOneRepMax(0, 5), 0.0001);
        assertEquals(247.5, LocalVolume.estimatedOneRepMax(225, 3), 0.0001);
    }

    @Test
    public void compute_skipsEmptySessionsAndBadNumbers() throws Exception {
        JSONObject noSets = new JSONObject().put("date", "2026-10-28T03:30:00.000Z");
        JSONObject summary = LocalVolume.compute(Collections.singletonList(new LocalVolume.Logged(noSets, null)),
                name -> null, 7, day("2026-10-27"), 420);
        assertEquals("a session with no sets is not a workout", 0, summary.getInt("workouts"));
        assertEquals(7, summary.getJSONArray("daily").length());

        JSONObject messy = new JSONObject()
                .put("local_date", "2026-10-27")
                .put("exercises", new JSONArray()
                        .put(new JSONObject().put("exercise", "Old Name").put("sets", new JSONArray()
                                .put(new JSONObject().put("reps", "5").put("weight", "100"))
                                .put(new JSONObject().put("reps", 5).put("weightLbs", -20))
                                .put(new JSONObject().put("reps", 0).put("weightLbs", 999))))
                        .put(new JSONObject().put("name", JSONObject.NULL).put("sets", new JSONArray()
                                .put(new JSONObject().put("reps", 2).put("weightLbs", 10)))));
        JSONObject v = LocalVolume.compute(Collections.singletonList(new LocalVolume.Logged(messy, null)),
                name -> null, 1, day("2026-10-27"), 0);
        assertEquals(1, v.getInt("workouts"));
        assertEquals(3, v.getInt("sets"));
        assertEquals(520, v.getDouble("total_volume"), 0.001);
        JSONArray exercises = v.getJSONArray("by_exercise");
        assertEquals("Old Name", exercises.getJSONObject(0).getString("name"));
        assertEquals(500, exercises.getJSONObject(0).getDouble("volume"), 0.001);
        assertEquals("Workout", exercises.getJSONObject(1).getString("name"));
        assertEquals("other", v.getJSONArray("by_body_part").getJSONObject(0).getString("body_part"));
    }

    @Test
    public void compute_weekTotalsCountOutsideTheRangeAndFutureDaysAreSkipped() throws Exception {
        long today = day("2026-12-08");   // Tuesday
        JSONObject sunday = set("2026-12-06", 10, 100);       // this week, but outside a 1-day range
        JSONObject lastWeek = set("2026-11-30", 10, 50);      // last week
        JSONObject tomorrow = set("2026-12-09", 10, 1000);    // not yet
        JSONObject v = LocalVolume.compute(Arrays.asList(
                new LocalVolume.Logged(sunday, null),
                new LocalVolume.Logged(lastWeek, null),
                new LocalVolume.Logged(tomorrow, null)), name -> "legs", 1, today, 0);
        assertEquals(1000, v.getDouble("this_week"), 0.001);
        assertEquals(500, v.getDouble("last_week"), 0.001);
        assertEquals(0, v.getInt("workouts"));
        assertEquals(0, v.getDouble("total_volume"), 0.001);
        // The weekly list runs from the range's week to this week
        JSONArray weekly = v.getJSONArray("weekly");
        assertEquals(1, weekly.length());
        assertEquals("2026-12-06", weekly.getJSONObject(0).getString("week_start"));
    }

    private static JSONObject set(String localDate, int reps, double pounds) throws Exception {
        return new JSONObject()
                .put("local_date", localDate)
                .put("exercises", new JSONArray().put(new JSONObject().put("name", "Barbell Squat")
                        .put("sets", new JSONArray().put(new JSONObject().put("reps", reps).put("weightLbs", pounds)))));
    }
}
