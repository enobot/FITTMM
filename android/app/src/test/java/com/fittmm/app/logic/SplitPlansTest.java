package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fittmm.app.data.LocalLibrary;
import com.fittmm.app.data.Week;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * FITTMM Android – Workout splits
 * TC-S01  Every split, equipment and weekday set gives the website's exact plan
 * TC-S02  Every suggested exercise is in the bundled library
 * TC-S03  Every split day has at least one exercise with every kind of equipment
 * TC-S04  Weekdays fill with the split's days in order, and the user's choice wins
 * TC-S05  Weekly sets count 1 for the main muscle and 0.5 for a helper
 */
public class SplitPlansTest {

    private static final String[] EQUIPMENT = {"gym", "dumbbell", "bodyweight"};

    private static List<SplitPlans.Day> daysFor(String spec) {
        if (!spec.startsWith("custom:")) {
            return SplitPlans.SPLITS.get(spec).days;
        }
        List<SplitPlans.Day> days = new ArrayList<>();
        String[] parts = spec.substring(7).split("\\|", -1);
        for (int i = 0; i < parts.length; i++) {
            List<String> groups = parts[i].isEmpty()
                    ? new ArrayList<>() : Arrays.asList(parts[i].split("\\+"));
            days.add(SplitPlans.buildCustomDay("Day " + (i + 1), groups));
        }
        return days;
    }

    private static List<String> weekdays(int mask) {
        List<String> ticked = new ArrayList<>();
        for (int i = 0; i < Week.DAYS.length; i++) {
            if ((mask & (1 << i)) != 0) ticked.add(Week.DAYS[i]);
        }
        return ticked;
    }

    private static String hash(Map<String, Integer> assignment, SplitPlans.Suggestion plan) throws Exception {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, Integer> entry : assignment.entrySet()) {
            s.append(entry.getKey()).append('|').append(entry.getValue()).append('\n');
            for (String name : plan.selectedByDay.get(entry.getKey())) s.append(name).append('\n');
        }
        for (Map.Entry<String, Double> entry : plan.weeklySets.entrySet()) {
            s.append("sets|").append(entry.getKey()).append('|')
                    .append(SplitPlans.formatSets(entry.getValue())).append('\n');
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.toString().getBytes(StandardCharsets.UTF_8));
        return String.format("%064x", new BigInteger(1, digest));
    }

    /** website_split_plans.txt was written by running the website's splitPlans.js. */
    @Test
    public void matchesTheWebsite() throws Exception {
        List<String> cases = Files.readAllLines(Paths.get("src/test/resources/website_split_plans.txt"),
                StandardCharsets.UTF_8);
        assertTrue(cases.size() > 250);
        for (String line : cases) {
            String[] part = line.split(";", -1);
            List<SplitPlans.Day> days = daysFor(part[0]);
            Map<String, Integer> overrides = new LinkedHashMap<>();
            if (!part[3].isEmpty()) {
                for (String choice : part[3].split(",")) {
                    String[] pair = choice.split("=");
                    overrides.put(pair[0], Integer.parseInt(pair[1]));
                }
            }
            Map<String, Integer> assignment =
                    SplitPlans.assignDays(weekdays(Integer.parseInt(part[2])), days.size(), overrides);
            assertEquals(line, part[4], hash(assignment, SplitPlans.suggest(days, assignment, part[1])));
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
        for (SplitPlans.Slot slot : SplitPlans.SLOTS.values()) {
            for (String equipment : EQUIPMENT) {
                for (String name : slot.options(equipment)) {
                    assertTrue(name, names.contains(name));
                }
            }
        }
    }

    @Test
    public void everySplitDayHasAnExercise() {
        for (SplitPlans.Split split : SplitPlans.SPLITS.values()) {
            for (String equipment : EQUIPMENT) {
                Map<String, Integer> assignment =
                        SplitPlans.assignDays(weekdays(127), split.days.size(), new LinkedHashMap<>());
                SplitPlans.Suggestion plan = SplitPlans.suggest(split.days, assignment, equipment);
                for (List<String> picked : plan.selectedByDay.values()) {
                    assertFalse(split.label + " " + equipment, picked.isEmpty());
                    assertEquals(picked.size(), new HashSet<>(picked).size());
                }
            }
        }
    }

    @Test
    public void weekdaysFillInOrderAndTheUsersChoiceWins() {
        Map<String, Integer> overrides = new LinkedHashMap<>();
        overrides.put("Friday", 0);
        Map<String, Integer> assignment =
                SplitPlans.assignDays(Arrays.asList("Monday", "Wednesday", "Friday"), 2, overrides);
        assertEquals(Arrays.asList(0, 1, 0), new ArrayList<>(assignment.values()));
    }

    @Test
    public void helpersCountHalf() {
        List<SplitPlans.Day> days = Arrays.asList(SplitPlans.buildCustomDay("Day 1", Arrays.asList("Chest")));
        Map<String, Integer> assignment =
                SplitPlans.assignDays(Arrays.asList("Monday"), 1, new LinkedHashMap<>());
        SplitPlans.Suggestion plan = SplitPlans.suggest(days, assignment, "gym");
        assertEquals(6.0, plan.weeklySets.get("Chest"), 0);
        assertEquals(3.0, plan.weeklySets.get("Triceps"), 0);
        assertEquals("4.5", SplitPlans.formatSets(4.5));
        assertEquals("6", SplitPlans.formatSets(6.0));
    }
}
