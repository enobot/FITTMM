package com.fittmm.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FITTMM Android – on-phone accounts (LocalServer)
 * The server's own tests (backend/tests/test_accounts_and_tracking.py) run
 * against the bundled library here, so the phone answers the way the API did.
 * TC-L01  Profile age, BMI and completeness (server TC14)
 * TC-L02  Bad birthdays and units are refused and change nothing (TC15)
 * TC-L03  Weigh-ins: history, same-day updates, deletes, dates (TC16, TC32)
 * TC-L04  The bundled library has 876 exercises with photos, steps and tips (TC17)
 * TC-L05  Library filters (TC18)
 * TC-L06  Custom exercises can't reuse a library or own name (TC19)
 * TC-L07  A plan saved with the app's own conversion reads back the same
 * TC-L08  Workouts come back newest first, and callers get copies
 * TC-L09  Volume summary, and everyday names get body parts (TC20, TC28)
 * TC-L10  Videos open a YouTube search; there's no key on the phone (TC22)
 * TC-L11  Remove all data keeps the name and email (TC25)
 * TC-L12  Unknown paths are 404s
 */
public class LocalServerTest {
    private static LocalLibrary library;

    private LocalServer server;
    private JSONObject account;
    private final long today = LocalVolume.dayNumber("2026-10-27");          // a Tuesday
    private final long now = ApiJson.parseInstant("2026-10-27T18:00:00Z");

    @BeforeClass
    public static void readLibrary() throws Exception {
        // Unit tests run from the app module's folder
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/exercise_library.json")),
                StandardCharsets.UTF_8);
        library = new LocalLibrary(json);
    }

    @Before
    public void newAccount() throws Exception {
        server = new LocalServer(library);
        account = LocalServer.newAccount("Person@Example.com".toLowerCase(Locale.US), "Pat", "Lee");
    }

    private LocalServer.Response call(String method, String path, JSONObject body) throws Exception {
        return server.handle(method, path, body, account, now, today);
    }

    private JSONObject ok(String method, String path, JSONObject body) throws Exception {
        LocalServer.Response response = call(method, path, body);
        assertEquals(response.body == null ? "" : response.body.toString(), 200, response.status);
        return (JSONObject) response.body;
    }

    private JSONArray okList(String path) throws Exception {
        LocalServer.Response response = call("GET", path, null);
        assertEquals(200, response.status);
        return (JSONArray) response.body;
    }

    private String detail(LocalServer.Response response) {
        return ((JSONObject) response.body).optString("detail");
    }

    // ---------- TC-L01 ----------

    @Test
    public void profile_ageBmiAndCompleteness() throws Exception {
        JSONObject fresh = ok("GET", "/profile", null);
        assertEquals("person@example.com", fresh.getString("email"));
        assertEquals("Pat", fresh.getString("fname"));
        assertTrue(fresh.isNull("age"));
        assertFalse(fresh.getBoolean("profile_complete"));
        assertEquals("imperial", fresh.getString("unit_system"));

        JSONObject p = ok("PATCH", "/profile", new JSONObject()
                .put("date_of_birth", "1995-06-01").put("height", 65).put("weight", 150));
        assertEquals(31, p.getInt("age"));   // turned 31 on 2026-06-01
        assertEquals("1995-06-01", p.getString("date_of_birth"));
        assertEquals(25.0, p.getDouble("bmi"), 0.001);
        assertEquals("Overweight", p.getString("bmi_category"));
        assertTrue(p.getBoolean("profile_complete"));

        p = ok("PATCH", "/profile", new JSONObject().put("height", 70).put("unit_system", "metric").put("goal_weight", 140));
        assertEquals(21.5, p.getDouble("bmi"), 0.001);
        assertEquals("Healthy weight", p.getString("bmi_category"));
        assertEquals("metric", p.getString("unit_system"));
        assertEquals(140, p.getDouble("goal_weight"), 0.001);

        // The app's own parser reads it
        UserProfile profile = ApiJson.profileFromApi(p);
        assertEquals(31, (int) profile.age);
        assertTrue(profile.profileComplete);
    }

    @Test
    public void profile_birthdayDayBeforeAndOn() {
        long day = LocalVolume.dayNumber("2026-05-31");
        assertEquals(Integer.valueOf(30), LocalServer.ageOn("1995-06-01", day));
        assertEquals(Integer.valueOf(31), LocalServer.ageOn("1995-06-01", day + 1));
        assertNull(LocalServer.ageOn("1900-01-01", day));
        assertNull(LocalServer.ageOn("not a day", day));
    }

    // ---------- TC-L02 ----------

    @Test
    public void profile_refusesBadValuesAndKeepsTheOldOnes() throws Exception {
        ok("PATCH", "/profile", new JSONObject().put("date_of_birth", "2000-01-01").put("height", 66));

        LocalServer.Response future = call("PATCH", "/profile", new JSONObject().put("date_of_birth", "2026-10-28"));
        assertEquals(422, future.status);
        assertEquals("Birthday can't be in the future", detail(future));

        LocalServer.Response young = call("PATCH", "/profile", new JSONObject().put("date_of_birth", "2016-01-01"));
        assertEquals(422, young.status);
        assertEquals("You must be at least 13 to use FITTMM", detail(young));

        assertEquals(422, call("PATCH", "/profile", new JSONObject().put("unit_system", "furlongs")).status);
        assertEquals(422, call("PATCH", "/profile", new JSONObject().put("height", 300)).status);
        assertEquals(422, call("PATCH", "/profile", new JSONObject().put("fname", "x".repeat(51))).status);

        // A bad field in the same request stops the good ones too
        assertEquals(422, call("PATCH", "/profile", new JSONObject().put("fname", "Sam").put("weight", 5)).status);

        JSONObject p = ok("GET", "/profile", null);
        assertEquals("2000-01-01", p.getString("date_of_birth"));
        assertEquals(66, p.getDouble("height"), 0.001);
        assertEquals("Pat", p.getString("fname"));
        assertEquals("imperial", p.getString("unit_system"));
    }

    // ---------- TC-L03 ----------

    @Test
    public void weights_historySameDayUpdatesAndDeletes() throws Exception {
        ok("PATCH", "/profile", new JSONObject().put("weight", 150));   // today's weigh-in
        ok("POST", "/profile/weights", new JSONObject().put("weight", 160).put("recorded_on", "2026-09-27"));
        JSONObject p = ok("GET", "/profile", null);
        assertEquals("an older entry must not replace today's weight", 150, p.getDouble("weight"), 0.001);
        assertEquals(160, p.getDouble("previous_weight"), 0.001);

        ok("PATCH", "/profile", new JSONObject().put("weight", 148));
        JSONArray entries = okList("/profile/weights");
        assertEquals("same-day update replaces today's entry", 2, entries.length());
        assertEquals(148, entries.getJSONObject(0).getDouble("weight"), 0.001);
        assertEquals("2026-10-27", entries.getJSONObject(0).getString("recorded_on"));
        assertEquals(160, entries.getJSONObject(1).getDouble("weight"), 0.001);

        ok("DELETE", "/profile/weights/" + entries.getJSONObject(0).getLong("id"), null);
        assertEquals(160, ok("GET", "/profile", null).getDouble("weight"), 0.001);

        LocalServer.Response missing = call("DELETE", "/profile/weights/9999", null);
        assertEquals(404, missing.status);
        assertEquals("Weight entry not found", detail(missing));

        ok("DELETE", "/profile/weights/" + entries.getJSONObject(1).getLong("id"), null);
        assertTrue(ok("GET", "/profile", null).isNull("weight"));
    }

    @Test
    public void weights_tomorrowIsAllowedButNotLater() throws Exception {
        assertEquals(200, call("POST", "/profile/weights", new JSONObject().put("weight", 148).put("recorded_on", "2026-10-28")).status);
        LocalServer.Response later = call("PATCH", "/profile", new JSONObject().put("weight", 147).put("recorded_on", "2026-10-29"));
        assertEquals(422, later.status);
        assertEquals("Date can't be in the future", detail(later));
        assertEquals(422, call("POST", "/profile/weights", new JSONObject().put("weight", 10)).status);
        assertEquals(422, call("POST", "/profile/weights", new JSONObject()).status);

        // The app's parser reads the history
        List<WeightEntry> parsed = ApiJson.weightsFromApi(okList("/profile/weights"));
        assertEquals(1, parsed.size());
        assertEquals("2026-10-28", parsed.get(0).recordedOn);
    }

    // ---------- TC-L04 ----------

    @Test
    public void library_hasEveryExerciseWithPhotosStepsAndTips() throws Exception {
        JSONArray all = okList("/workout/exercises");
        assertEquals(876, all.length());
        JSONObject squat = null;
        for (int i = 0; i < all.length(); i++) {
            if ("Barbell Squat".equals(all.getJSONObject(i).getString("name"))) {
                squat = all.getJSONObject(i);
            }
        }
        assertNotNull(squat);
        assertTrue(squat.getString("image").startsWith(LocalLibrary.IMAGE_BASE_URL));
        assertTrue(squat.getString("image").endsWith(".jpg"));
        assertEquals(2, squat.getJSONArray("images").length());
        assertEquals("legs", squat.getString("body_part"));
        assertTrue(squat.isNull("userid"));

        JSONObject detail = ok("GET", "/workout/exercises/" + squat.getLong("id"), null);
        assertTrue(detail.getJSONArray("instructions").length() >= 3);
        boolean mentionsKnees = false;
        JSONArray tips = detail.getJSONArray("tips");
        for (int i = 0; i < tips.length(); i++) {
            mentionsKnees |= tips.getString(i).contains("knees");
        }
        assertTrue(mentionsKnees);
        assertEquals("how to do Barbell Squat proper form", detail.getString("video_query"));

        // Sorted by name, ignoring case, and the app's parser reads every row
        for (int i = 1; i < all.length(); i++) {
            String before = all.getJSONObject(i - 1).getString("name").toLowerCase(Locale.US);
            String after = all.getJSONObject(i).getString("name").toLowerCase(Locale.US);
            assertTrue(before + " / " + after, before.compareTo(after) <= 0);
        }
        assertEquals(876, ApiJson.exercisesFromApi(all).size());
        ExerciseDetail parsed = ApiJson.detailFromApi(detail);
        assertEquals("Barbell Squat", parsed.exercise.name);
        assertFalse(parsed.exercise.custom);

        LocalServer.Response missing = call("GET", "/workout/exercises/5000", null);
        assertEquals(404, missing.status);
        assertEquals("Exercise not found", detail(missing));
    }

    // ---------- TC-L05 ----------

    @Test
    public void library_filters() throws Exception {
        JSONArray chest = okList("/workout/exercises?body_part=chest");
        assertTrue(chest.length() > 0);
        for (int i = 0; i < chest.length(); i++) {
            assertEquals("chest", chest.getJSONObject(i).getString("body_part"));
        }
        JSONArray found = okList("/workout/exercises?q=bench%20press");
        assertTrue(found.length() > 0);
        for (int i = 0; i < found.length(); i++) {
            assertTrue(found.getJSONObject(i).getString("name").toLowerCase(Locale.US).contains("bench press"));
        }
    }

    // ---------- TC-L06 ----------

    @Test
    public void customExercises_namesMustBeNew() throws Exception {
        JSONObject made = ok("POST", "/workout/exercises", new JSONObject().put("name", "  My Cable Thing ").put("body_part", " Back "));
        assertEquals("My Cable Thing", made.getString("name"));
        assertEquals("back", made.getString("body_part"));
        assertTrue(made.getLong("id") >= LocalServer.FIRST_CUSTOM_ID);
        assertEquals(1, made.getInt("userid"));
        assertTrue(ApiJson.exerciseFromApi(made).custom);

        LocalServer.Response again = call("POST", "/workout/exercises", new JSONObject().put("name", "my cable thing"));
        assertEquals(400, again.status);
        assertEquals("Exercise with name 'my cable thing' already exists", detail(again));
        assertEquals("a library name still counts as taken",
                400, call("POST", "/workout/exercises", new JSONObject().put("name", "barbell squat")).status);
        assertEquals(400, call("POST", "/workout/exercises", new JSONObject().put("name", "   ")).status);
        assertEquals(400, call("POST", "/workout/exercises", new JSONObject().put("name", "x".repeat(101))).status);

        JSONArray all = okList("/workout/exercises");
        assertEquals(877, all.length());
        List<String> custom = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            if (!all.getJSONObject(i).isNull("userid")) {
                custom.add(all.getJSONObject(i).getString("name"));
            }
        }
        assertEquals(Arrays.asList("My Cable Thing"), custom);

        JSONObject detail = ok("GET", "/workout/exercises/" + made.getLong("id"), null);
        assertEquals(0, detail.getJSONArray("instructions").length());
        assertTrue(detail.getJSONArray("tips").length() >= 1);
    }

    // ---------- TC-L07 ----------

    @Test
    public void plan_savedWithTheAppsConversionReadsBackTheSame() throws Exception {
        LocalServer.Response none = call("GET", "/workout/plan", null);
        assertEquals(404, none.status);
        assertEquals("Plan not found", detail(none));

        JSONObject custom = ok("POST", "/workout/exercises", new JSONObject().put("name", "Hip Thrusts"));
        Map<String, Long> ids = new HashMap<>();
        JSONArray all = okList("/workout/exercises");
        for (int i = 0; i < all.length(); i++) {
            ids.put(all.getJSONObject(i).getString("name").toLowerCase(Locale.US), all.getJSONObject(i).getLong("id"));
        }
        assertEquals(Long.valueOf(custom.getLong("id")), ids.get("hip thrusts"));

        WorkoutPlan plan = new WorkoutPlan();
        plan.name = "Legs";
        for (String day : Week.DAYS) {
            plan.days.put(day, new ArrayList<>());
        }
        plan.days.get("Tuesday").addAll(Arrays.asList("Barbell Squat", "Hip Thrusts"));
        plan.days.get("Saturday").add("Barbell Deadlift");
        ok("PUT", "/workout/plan", ApiJson.planToApi(plan, ids));

        WorkoutPlan back = ApiJson.planFromApi(ok("GET", "/workout/plan", null));
        assertEquals("Legs", back.name);
        assertEquals(Arrays.asList("Barbell Squat", "Hip Thrusts"), back.days.get("Tuesday"));
        assertEquals(Arrays.asList("Barbell Deadlift"), back.days.get("Saturday"));
        assertTrue(back.days.get("Monday").isEmpty());

        // A bad row is refused and the saved plan stays as it was
        JSONObject bad = ApiJson.planToApi(plan, ids);
        bad.getJSONArray("workouts").getJSONObject(0).getJSONArray("workout_exercises")
                .put(new JSONObject().put("exerciseid", 4242).put("day_of_week", 1));
        LocalServer.Response refused = call("PUT", "/workout/plan", bad);
        assertEquals(404, refused.status);
        assertEquals("Exercise 4242 not found", detail(refused));
        JSONObject badDay = ApiJson.planToApi(plan, ids);
        badDay.getJSONArray("workouts").getJSONObject(0).getJSONArray("workout_exercises")
                .put(new JSONObject().put("exerciseid", ids.get("barbell squat")).put("day_of_week", 7));
        assertEquals(400, call("PUT", "/workout/plan", badDay).status);
        assertEquals(Arrays.asList("Barbell Deadlift"), ApiJson.planFromApi(ok("GET", "/workout/plan", null)).days.get("Saturday"));
    }

    // ---------- TC-L08 ----------

    @Test
    public void sessions_newestFirstAndCallersGetCopies() throws Exception {
        LocalServer.Response first = server.handle("POST", "/workout/sessions",
                new JSONObject().put("payload", payload("2026-10-26", "Barbell Squat", 5, 200)), account,
                now - 86_400_000L, today);
        assertEquals(200, first.status);
        JSONObject second = ok("POST", "/workout/sessions",
                new JSONObject().put("payload", payload("2026-10-27", "Barbell Bench Press - Medium Grip", 8, 135)));
        assertEquals("2026-10-27T18:00:00.000Z", second.getString("logged_at"));

        JSONArray rows = okList("/workout/sessions");
        assertEquals(2, rows.length());
        assertEquals(second.getLong("id"), rows.getJSONObject(0).getLong("id"));

        // Changing what came back doesn't change what's saved
        rows.getJSONObject(0).getJSONObject("payload").put("day", "Changed");
        assertEquals("Tuesday", okList("/workout/sessions").getJSONObject(0).getJSONObject("payload").getString("day"));

        WorkoutSession parsed = ApiJson.sessionFromApi(okList("/workout/sessions").getJSONObject(0));
        assertEquals("2026-10-27", parsed.localDate);
        assertEquals(1, parsed.entries.size());
        assertEquals(3, parsed.entries.get(0).sets);

        assertEquals(422, call("POST", "/workout/sessions", new JSONObject()).status);
    }

    // ---------- TC-L09 ----------

    @Test
    public void volume_summaryMatchesTheServer() throws Exception {
        // Same workouts as the server's TC20
        JSONObject todayWorkout = workout("2026-10-27", new Object[][]{
                {"Barbell Squat", 5, 200.0}, {"Barbell Squat", 5, 200.0}, {"Pushups", 20, 0.0}});
        JSONObject lastWeek = workout("2026-10-20", new Object[][]{{"Barbell Squat", 3, 225.0}});
        ok("POST", "/workout/sessions", new JSONObject().put("payload", todayWorkout));
        ok("POST", "/workout/sessions", new JSONObject().put("payload", lastWeek));

        JSONObject v = ok("GET", "/workout/volume?days=30&today=2026-10-27&tz_offset=420", null);
        assertEquals(2675, v.getDouble("total_volume"), 0.001);
        assertEquals(2, v.getInt("workouts"));
        assertEquals(4, v.getInt("sets"));
        assertEquals(33, v.getInt("reps"));
        assertEquals(2000, v.getDouble("this_week"), 0.001);
        assertEquals(675, v.getDouble("last_week"), 0.001);
        JSONObject squat = v.getJSONArray("by_exercise").getJSONObject(0);
        assertEquals("Barbell Squat", squat.getString("name"));
        assertEquals(225, squat.getDouble("best_weight"), 0.001);
        assertEquals(3, squat.getInt("best_set_reps"));
        assertEquals(247.5, squat.getDouble("estimated_1rm"), 0.001);
        assertEquals("legs", squat.getString("body_part"));
        JSONObject legs = v.getJSONArray("by_body_part").getJSONObject(0);
        assertEquals("legs", legs.getString("body_part"));
        assertEquals(2675, legs.getDouble("volume"), 0.001);
        assertEquals(3, legs.getInt("sets"));
        JSONArray daily = v.getJSONArray("daily");
        assertEquals(30, daily.length());
        assertEquals("2026-10-27", daily.getJSONObject(29).getString("date"));
        assertEquals(2000, daily.getJSONObject(29).getDouble("volume"), 0.001);

        VolumeSummary parsed = ApiJson.volumeFromApi(v);
        assertEquals(2675, parsed.totalVolume, 0.001);
        assertEquals(30, parsed.daily.size());

        assertEquals(422, call("GET", "/workout/volume?days=0", null).status);
        assertEquals(422, call("GET", "/workout/volume?days=30&today=soon", null).status);
    }

    @Test
    public void volume_everydayNamesGetLibraryBodyParts() throws Exception {
        // The plan builder saves quick picks like "Hip Thrusts" as custom exercises without a body part
        ok("POST", "/workout/exercises", new JSONObject().put("name", "Hip Thrusts"));
        ok("POST", "/workout/sessions", new JSONObject().put("payload", workout("2026-10-27", new Object[][]{
                {"Hip Thrusts", 10, 225.0}, {"Mystery Move", 10, 10.0}})));
        JSONObject v = ok("GET", "/workout/volume?days=7&today=2026-10-27", null);
        Map<String, Double> parts = new HashMap<>();
        JSONArray byPart = v.getJSONArray("by_body_part");
        for (int i = 0; i < byPart.length(); i++) {
            parts.put(byPart.getJSONObject(i).getString("body_part"), byPart.getJSONObject(i).getDouble("volume"));
        }
        Map<String, Double> expected = new HashMap<>();
        expected.put("glutes", 2250.0);
        expected.put("other", 100.0);
        assertEquals(expected, parts);
    }

    // ---------- TC-L10 ----------

    @Test
    public void videos_openAYouTubeSearch() throws Exception {
        long squatId = okList("/workout/exercises?q=barbell%20squat").getJSONObject(0).getLong("id");
        JSONObject body = ok("GET", "/workout/exercises/" + squatId + "/videos", null);
        assertFalse(body.getBoolean("configured"));
        assertEquals(0, body.getJSONArray("videos").length());
        assertTrue(body.getString("search_url"),
                body.getString("search_url").startsWith("https://www.youtube.com/results?search_query=how+to+do+barbell+squat"));

        JSONObject searched = ok("GET", "/workout/videos?q=" + "Romanian%20%20Deadlift", null);
        assertEquals("romanian deadlift", searched.getString("query"));
        ExerciseDetail.VideoSearch parsed = ApiJson.videosFromApi(searched);
        assertFalse(parsed.configured);
        assertEquals("https://www.youtube.com/results?search_query=romanian+deadlift", parsed.searchUrl);

        assertEquals(422, call("GET", "/workout/videos?q=a", null).status);
        assertEquals("a+%26+b%2A~", LocalServer.quotePlus("a & b*~"));
    }

    // ---------- TC-L11 ----------

    @Test
    public void wipe_keepsNameAndEmailOnly() throws Exception {
        ok("PATCH", "/profile", new JSONObject().put("date_of_birth", "1995-06-01").put("height", 65)
                .put("weight", 150).put("gender", "female").put("unit_system", "metric"));
        ok("POST", "/profile/weights", new JSONObject().put("weight", 151));
        ok("POST", "/workout/exercises", new JSONObject().put("name", "My Move"));
        ok("POST", "/workout/sessions", new JSONObject().put("payload", payload("2026-10-27", "My Move", 5, 50)));

        ok("DELETE", "/auth/me/data", null);
        assertEquals(0, okList("/profile/weights").length());
        assertEquals(0, okList("/workout/sessions").length());
        assertEquals(876, okList("/workout/exercises").length());
        assertEquals(404, call("GET", "/workout/plan", null).status);
        JSONObject p = ok("GET", "/profile", null);
        assertTrue(p.isNull("weight"));
        assertTrue(p.isNull("age"));
        assertTrue(p.isNull("gender"));
        assertFalse(p.getBoolean("profile_complete"));
        assertEquals("Pat", p.getString("fname"));
        assertEquals("person@example.com", p.getString("email"));
        assertEquals("metric", p.getString("unit_system"));
    }

    // ---------- TC-L12 ----------

    @Test
    public void unknownPathsAreNotFound() throws Exception {
        assertEquals(404, call("GET", "/nope", null).status);
        assertEquals(404, call("POST", "/profile", null).status);
        assertEquals(404, call("GET", "/workout/exercises/abc", null).status);
    }

    // ---------- Helpers ----------

    /** One exercise, three identical sets, saved the way the record screen saves it. */
    private static JSONObject payload(String day, String name, int reps, double weight) throws Exception {
        return workout(day, new Object[][]{{name, reps, weight}, {name, reps, weight}, {name, reps, weight}});
    }

    /** Rows of {name, reps, pounds}; each row is one set. Uses the app's own payload builder. */
    private static JSONObject workout(String day, Object[][] sets) throws Exception {
        WorkoutSession session = new WorkoutSession();
        session.day = "Tuesday";
        for (Object[] set : sets) {
            SessionEntry entry = new SessionEntry();
            entry.name = (String) set[0];
            entry.sets = 1;
            entry.reps = (Integer) set[1];
            entry.weightLbs = (Double) set[2];
            session.entries.add(entry);
        }
        return ApiJson.sessionToPayload(session, day, day + "T18:00:00.000Z");
    }
}
