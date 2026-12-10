package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.fittmm.app.data.LocalLibrary;
import com.fittmm.app.data.Target;
import com.fittmm.app.data.WorkoutPlan;

import org.json.JSONObject;
import org.junit.Test;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * FITTMM Android – Recommend a workout
 * TC-R01  Every goal, split, day count and focus gives the website's exact plan
 * TC-R02  Every suggested exercise is in the bundled library
 * TC-R03  Swapping between compound and isolation moves changes reps and rest
 * TC-R04  Targets read like the website's
 * TC-R05  Only kept exercises are saved, with typed numbers held to the limits
 */
public class RecommenderTest {

    private static String hash(Recommender.Plan plan) throws Exception {
        StringBuilder s = new StringBuilder();
        for (Recommender.Session day : plan.days) {
            s.append(day.day).append('|').append(day.title).append('\n');
            for (Recommender.Item e : day.exercises) {
                Target t = e.target;
                s.append(e.muscle).append('|').append(e.name).append('|').append(e.compound).append('|')
                        .append(t.sets).append('|').append(t.reps).append('|').append(t.repsMax).append('|')
                        .append(t.restSeconds).append('|').append(t.progression).append('\n');
            }
        }
        for (String note : plan.notes) {
            s.append("note|").append(note).append('\n');
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes(StandardCharsets.UTF_8));
        return String.format("%064x", new BigInteger(1, digest));
    }

    /** website_plans.txt was written by running the website's recommend.js. */
    @Test
    public void matchesTheWebsite() throws Exception {
        List<String> cases = Files.readAllLines(Paths.get("src/test/resources/website_plans.txt"),
                StandardCharsets.UTF_8);
        assertTrue(cases.size() > 200);
        for (String line : cases) {
            String[] part = line.split(";", -1);
            List<String> focus = part[3].isEmpty() ? new ArrayList<>() : Arrays.asList(part[3].split(","));
            Recommender.Plan plan = Recommender.recommend(part[0], part[1], Integer.parseInt(part[2]), focus);
            assertEquals(line, part[4], hash(plan));
        }
    }

    @Test
    public void everyExerciseIsInTheLibrary() throws Exception {
        LocalLibrary library = new LocalLibrary(new String(
                Files.readAllBytes(Paths.get("src/main/assets/exercise_library.json")), StandardCharsets.UTF_8));
        Set<String> names = new HashSet<>();
        for (JSONObject entry : library.all()) {
            names.add(entry.getString("name"));
        }
        for (String muscle : Recommender.MUSCLES.keySet()) {
            for (Recommender.Choice choice : Recommender.pool(muscle)) {
                assertTrue(choice.name, names.contains(choice.name));
            }
        }
    }

    @Test
    public void swappingToAnIsolationMoveChangesTheTargets() {
        Recommender.Plan plan = Recommender.recommend("growth", "full", 3, Arrays.asList("chest"));
        Recommender.Item item = plan.days.get(0).exercises.get(0);
        int sets = item.target.sets;
        Recommender.swap("growth", item, "Butterfly");
        assertEquals("Butterfly", item.name);
        assertEquals(Integer.valueOf(sets), item.target.sets);
        assertEquals(Integer.valueOf(10), item.target.reps);
        assertEquals(Integer.valueOf(90), item.target.restSeconds);
    }

    @Test
    public void targetSummary() {
        assertEquals("4 × 8–12 · rest 2 min", new Target(4, 8, 12, 120, null).summary());
        assertEquals("3 sets · rest 90 s", new Target(3, null, null, 90, null).summary());
        assertEquals("5 reps", new Target(null, 5, 5, null, null).summary());
        assertEquals("", new Target().summary());
    }

    @Test
    public void onlyKeptExercisesAreSavedWithinTheLimits() {
        Recommender.Plan plan = Recommender.recommend("growth", "full", 3, Arrays.asList("back", "chest"));
        Recommender.Session monday = plan.days.get(0);
        Recommender.Item kept = monday.exercises.get(0);
        Recommender.Item dropped = monday.exercises.get(1);
        kept.target.sets = 99;
        kept.target.repsMax = 2;
        dropped.picked = false;

        WorkoutPlan week = Recommender.toWeek(plan, "growth", "full", Arrays.asList("back", "chest"));
        assertEquals("Muscle growth · Full body", week.name);
        assertEquals("Focus: Chest, Back · 3 days a week", week.description);
        assertEquals(Integer.valueOf(20), week.target("Monday", kept.name).sets);
        assertEquals(week.target("Monday", kept.name).reps, week.target("Monday", kept.name).repsMax);
        assertTrue(!week.days.get("Monday").contains(dropped.name));
        assertTrue(week.days.get("Tuesday").isEmpty());
    }
}
