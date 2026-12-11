package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.fittmm.app.data.WorkoutPlan;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * FITTMM Android – Split picker choices
 * TC-P01  Build it myself suggests nothing and leaves the plan empty
 * TC-P02  The picks go into the plan's days, with no sets or reps saved
 * TC-P03  The split's name is used only when the plan has none
 * TC-P04  A custom day on a weekday needs muscles; unused days are listed
 * TC-P05  Weekday choices are cleared when the list of days changes
 * TC-P06  Custom is held to between 1 and 7 days
 */
public class SplitSetupTest {

    private static final List<String> MON_WED = Arrays.asList("Monday", "Wednesday");

    private static WorkoutPlan emptyPlan(List<String> weekdays) {
        WorkoutPlan plan = new WorkoutPlan();
        for (String day : weekdays) plan.days.put(day, new ArrayList<>());
        return plan;
    }

    @Test
    public void buildItMyselfChangesNothing() {
        SplitSetup setup = new SplitSetup();
        assertNull(setup.preview(MON_WED));
        WorkoutPlan plan = emptyPlan(MON_WED);
        setup.fill(plan, "");
        assertFalse(plan.hasSelections());
        assertEquals("My plan", plan.name);
    }

    @Test
    public void picksGoIntoThePlanWithoutTargets() {
        SplitSetup setup = new SplitSetup();
        setup.changeSplit("upperLower");
        WorkoutPlan plan = emptyPlan(MON_WED);
        setup.fill(plan, "");
        assertEquals(setup.preview(MON_WED).selectedByDay.get("Monday"), plan.days.get("Monday"));
        assertEquals("Barbell Bench Press - Medium Grip", plan.days.get("Monday").get(0));
        assertEquals("Barbell Squat", plan.days.get("Wednesday").get(0));
        assertTrue(plan.targets.isEmpty());
    }

    @Test
    public void theSplitNamesAnUnnamedPlan() {
        SplitSetup setup = new SplitSetup();
        setup.changeSplit("ppl");
        WorkoutPlan unnamed = emptyPlan(MON_WED);
        setup.fill(unnamed, "  ");
        assertEquals("Push / Pull / Legs", unnamed.name);
        WorkoutPlan named = emptyPlan(MON_WED);
        setup.fill(named, " Summer ");
        assertEquals("Summer", named.name);
        setup.changeSplit("custom");
        WorkoutPlan custom = emptyPlan(MON_WED);
        setup.fill(custom, "");
        assertEquals("Custom", custom.name);
    }

    @Test
    public void customDaysOnAWeekdayNeedMuscles() {
        SplitSetup setup = new SplitSetup();
        setup.changeSplit("custom");
        assertFalse(setup.preview(MON_WED).ready);
        setup.toggleGroup(0, "Chest");
        assertTrue(setup.preview(MON_WED).ready);
        setup.addDay();
        setup.addDay();
        setup.toggleGroup(1, "Back");
        setup.customDays.get(1).name = "Pulling";
        SplitSetup.Preview preview = setup.preview(MON_WED);
        assertTrue(preview.ready);
        assertEquals(Arrays.asList("Day 3"), preview.unscheduled);
        assertEquals("Day 1", setup.optionLabel(preview, 0));
        assertEquals("Day 2: Pulling", setup.optionLabel(preview, 1));
    }

    @Test
    public void weekdayChoicesAreClearedWhenTheDaysChange() {
        SplitSetup setup = new SplitSetup();
        setup.changeSplit("ppl");
        setup.overrides.put("Monday", 2);
        assertEquals(Integer.valueOf(2), setup.preview(MON_WED).assignment.get("Monday"));
        setup.changeSplit("ppl");
        assertEquals(Integer.valueOf(2), setup.preview(MON_WED).assignment.get("Monday"));
        setup.changeSplit("upperLower");
        assertTrue(setup.overrides.isEmpty());
        setup.changeSplit("custom");
        setup.overrides.put("Monday", 0);
        setup.addDay();
        assertTrue(setup.overrides.isEmpty());
        setup.overrides.put("Monday", 1);
        setup.removeDay(1);
        assertTrue(setup.overrides.isEmpty());
    }

    @Test
    public void customHasOneToSevenDays() {
        SplitSetup setup = new SplitSetup();
        setup.removeDay(0);
        assertEquals(1, setup.customDays.size());
        for (int i = 0; i < 10; i++) setup.addDay();
        assertEquals(7, setup.customDays.size());
    }
}
