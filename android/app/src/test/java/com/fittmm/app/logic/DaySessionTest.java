package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fittmm.app.data.ApiJson;
import com.fittmm.app.data.SessionEntry;
import com.fittmm.app.data.WorkoutSession;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/**
 * FITTMM Android – the homepage's day card (same as the website's "Today's session")
 * TC-A16  A workout's day is the user's own calendar day, not the server's
 * TC-A17  A weekday maps to its date in this Sunday-to-Saturday week
 * TC-A18  Planned exercises come first, logged sets group up, and the day total adds up
 */
public class DaySessionTest {
    private static final TimeZone LA = TimeZone.getTimeZone("America/Los_Angeles");

    private static WorkoutSession session(long loggedAt, String day, SessionEntry... entries) {
        WorkoutSession s = new WorkoutSession();
        s.loggedAt = loggedAt;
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
    public void dayIsTheUsersOwnDay() throws Exception {
        // 9:30 PM in California is already the next day in UTC
        String late = "\"date\":\"2026-12-07T05:30:00.000Z\"";
        WorkoutSession saved = ApiJson.sessionFromApi(new JSONObject(
                "{\"id\":1,\"payload\":{" + late + ",\"local_date\":\"2026-12-06\",\"exercises\":[]}}"));
        assertEquals("2026-12-06", saved.localDate);
        assertEquals("2026-12-06", DaySession.dayOf(saved, TimeZone.getTimeZone("UTC")));

        WorkoutSession older = ApiJson.sessionFromApi(new JSONObject("{\"id\":2,\"payload\":{" + late + "}}"));
        assertEquals("", older.localDate);
        assertEquals("2026-12-06", DaySession.dayOf(older, LA));
        assertEquals("2026-12-07", DaySession.dayOf(older, TimeZone.getTimeZone("UTC")));

        WorkoutSession junk = ApiJson.sessionFromApi(new JSONObject(
                "{\"id\":3,\"payload\":{" + late + ",\"local_date\":\"yesterday!\"}}"));
        assertEquals("", junk.localDate);
        assertEquals("", DaySession.dayOf(new WorkoutSession(), LA));
    }

    @Test
    public void weekdayToDate() {
        Calendar monday = Calendar.getInstance(LA);
        monday.clear();
        monday.set(2026, Calendar.DECEMBER, 7);
        assertEquals("2026-12-06", DaySession.isoDay(DaySession.dateThisWeek("Sunday", monday)));
        assertEquals("2026-12-07", DaySession.isoDay(DaySession.dateThisWeek("Monday", monday)));
        assertEquals("2026-12-12", DaySession.isoDay(DaySession.dateThisWeek("Saturday", monday)));
    }

    @Test
    public void plannedFirstThenExtras() {
        String day = "2026-12-07";
        WorkoutSession first = session(1000, day, sets("Squats", 2, 5, 185), sets("Squats", 1, 0, 185));
        WorkoutSession second = session(2000, day, sets("squats ", 1, 3, 205), sets("Lunges", 3, 10, 0));
        WorkoutSession third = session(3000, day, sets("Squats", 1, 3, 205));
        WorkoutSession otherDay = session(500, "2026-12-06", sets("Squats", 5, 5, 200));
        // Out of order on purpose: sets should still read in the order they were done
        List<WorkoutSession> all = Arrays.asList(third, otherDay, second, first);

        List<DaySession.Row> rows = DaySession.rows(Arrays.asList("Squats", "Hip Thrusts", "squats"), all, day, LA);
        assertEquals(3, rows.size());

        DaySession.Row squats = rows.get(0);
        assertEquals("Squats", squats.name);
        assertEquals(2, squats.groups.size());
        assertEquals(2, squats.groups.get(0).sets);
        assertEquals(185.0, squats.groups.get(0).weightLbs, 0.001);
        assertEquals(2, squats.groups.get(1).sets);
        assertEquals(3, squats.groups.get(1).reps);
        assertEquals(2 * 5 * 185 + 2 * 3 * 205, squats.volume(), 0.001);

        assertEquals("Hip Thrusts", rows.get(1).name);
        assertFalse(rows.get(1).logged());

        assertEquals("Lunges", rows.get(2).name);
        assertTrue(rows.get(2).logged());
        assertEquals(0.0, rows.get(2).volume(), 0.001);

        assertEquals(2 * 5 * 185 + 2 * 3 * 205, DaySession.total(rows), 0.001);
        assertTrue(DaySession.anyLogged(rows));
        // The loaded workouts themselves are left alone
        assertEquals(1, third.entries.get(0).sets);
    }

    @Test
    public void nothingLogged() {
        List<DaySession.Row> rows = DaySession.rows(Collections.singletonList("Squats"),
                Collections.emptyList(), "2026-12-07", LA);
        assertEquals(1, rows.size());
        assertFalse(DaySession.anyLogged(rows));
        assertEquals(0.0, DaySession.total(rows), 0.001);
        assertTrue(DaySession.rows(Collections.emptyList(), Collections.emptyList(), "2026-12-07", LA).isEmpty());
    }
}
