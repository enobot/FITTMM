package com.fittmm.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * FITTMM Android – sets, rep range, rest and progression on a plan
 * TC-T01  Targets survive saving and reading back on the phone, in order
 * TC-T02  Targets survive being passed between screens
 * TC-T03  Plans without targets still read
 * TC-T04  Out-of-range targets are refused and the old plan stays
 */
public class PlanTargetsTest {
    private final Target target = new Target(4, 8, 12, 120, "Add weight at 12 reps.");

    private static LocalServer server() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/exercise_library.json")),
                StandardCharsets.UTF_8);
        return new LocalServer(new LocalLibrary(json));
    }

    private static Map<String, Long> ids(LocalServer server, JSONObject account) throws Exception {
        JSONArray all = (JSONArray) server.handle("GET", "/workout/exercises", null, account, 0, 0).body;
        Map<String, Long> ids = new HashMap<>();
        for (Exercise exercise : ApiJson.exercisesFromApi(all)) {
            ids.put(exercise.name.toLowerCase(java.util.Locale.US), exercise.apiId());
        }
        return ids;
    }

    private WorkoutPlan plan() {
        WorkoutPlan plan = new WorkoutPlan();
        plan.days.put("Monday", Arrays.asList("Barbell Squat", "Barbell Curl"));
        plan.setTarget("Monday", "Barbell Squat", target);
        return plan;
    }

    @Test
    public void targetsAreSavedOnThePhone() throws Exception {
        LocalServer server = server();
        JSONObject account = LocalServer.newAccount("a@example.com", "A", "B");
        JSONObject body = ApiJson.planToApi(plan(), ids(server, account));
        assertEquals(200, server.handle("PUT", "/workout/plan", body, account, 0, 0).status);

        WorkoutPlan saved = ApiJson.planFromApi(
                (JSONObject) server.handle("GET", "/workout/plan", null, account, 0, 0).body);
        assertEquals(Arrays.asList("Barbell Squat", "Barbell Curl"), saved.days.get("Monday"));
        assertEquals(target, saved.target("Monday", "barbell squat"));
        assertNull(saved.target("Monday", "Barbell Curl"));
    }

    @Test
    public void targetsAreKeptBetweenScreens() {
        WorkoutPlan copy = WorkoutPlan.fromJson(plan().normalized().toJson());
        assertEquals(target, copy.target("Monday", "Barbell Squat"));
    }

    @Test
    public void olderPlansStillRead() {
        WorkoutPlan old = WorkoutPlan.fromJson("{\"name\":\"x\",\"days\":{\"Sunday\":[\"Boo\"]}}");
        assertTrue(old.targets.isEmpty());
        assertEquals(Arrays.asList("Boo"), old.days.get("Sunday"));
    }

    @Test
    public void outOfRangeTargetsChangeNothing() throws Exception {
        LocalServer server = server();
        JSONObject account = LocalServer.newAccount("a@example.com", "A", "B");
        Map<String, Long> ids = ids(server, account);
        server.handle("PUT", "/workout/plan", ApiJson.planToApi(plan(), ids), account, 0, 0);
        WorkoutPlan bad = plan();
        bad.setTarget("Monday", "Barbell Squat", new Target(21, 8, 12, 120, null));
        assertEquals(422, server.handle("PUT", "/workout/plan", ApiJson.planToApi(bad, ids), account, 0, 0).status);
        WorkoutPlan saved = ApiJson.planFromApi(
                (JSONObject) server.handle("GET", "/workout/plan", null, account, 0, 0).body);
        assertEquals(target, saved.target("Monday", "Barbell Squat"));
    }
}
