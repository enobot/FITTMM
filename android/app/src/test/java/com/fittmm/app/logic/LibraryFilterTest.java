package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fittmm.app.data.Exercise;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * FITTMM Android – exercise library filters (same as the website)
 * TC-A13  Equipment choices come from the exercises, once each, A to Z
 * TC-A14  Search, body part, equipment and level all have to match
 * TC-A15  Empty filters mean "any"
 */
public class LibraryFilterTest {

    private static Exercise exercise(String name, String part, String equipment, String level) {
        Exercise e = new Exercise("1", name, part, "", false);
        e.equipment = equipment;
        e.level = level;
        return e;
    }

    private final Exercise bench = exercise("Barbell Bench Press", "chest", "barbell", "beginner");
    private final Exercise flye = exercise("Dumbbell Flyes", "chest", "dumbbell", "intermediate");
    private final Exercise squat = exercise("Barbell Squat", "legs", "barbell", "beginner");
    private final Exercise pistol = exercise("Pistol Squat", "legs", "body only", "expert");
    private final Exercise mine = exercise("My Curl", "bicep", "", "");
    private final List<Exercise> all = Arrays.asList(bench, flye, squat, pistol, mine);

    @Test
    public void equipmentChoices() {
        assertEquals(Arrays.asList("barbell", "body only", "dumbbell"), LibraryFilter.equipmentOptions(all));
        assertEquals(Collections.emptyList(), LibraryFilter.equipmentOptions(Collections.singletonList(mine)));
    }

    @Test
    public void everyFilterHasToMatch() {
        assertEquals(Arrays.asList(bench, squat), LibraryFilter.filter(all, "", "", "barbell", ""));
        assertEquals(Collections.singletonList(squat), LibraryFilter.filter(all, "", "legs", "barbell", "beginner"));
        assertEquals(Collections.singletonList(pistol), LibraryFilter.filter(all, "", "", "", "expert"));
        assertEquals(Arrays.asList(squat, pistol), LibraryFilter.filter(all, "  SQUAT ", "", "", ""));
        assertEquals(Collections.emptyList(), LibraryFilter.filter(all, "squat", "chest", "", ""));
        assertFalse(LibraryFilter.matches(mine, "", "", "barbell", ""));
        assertFalse(LibraryFilter.matches(mine, "", "", "", "beginner"));
    }

    @Test
    public void emptyMeansAny() {
        assertEquals(all, LibraryFilter.filter(all, "", "", "", ""));
        assertEquals(all, LibraryFilter.filter(all, null, null, null, null));
        assertTrue(LibraryFilter.matches(mine, "curl", "bicep", "", ""));
    }
}
