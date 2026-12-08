package com.fittmm.app.logic;

import com.fittmm.app.data.Exercise;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * The exercise library's search and filters, the same rules the website uses:
 * the name has to contain the search, and each filter that isn't "Any" has to match.
 */
public final class LibraryFilter {
    /** Levels the exercise data uses, easiest first. */
    public static final String[] LEVELS = {"beginner", "intermediate", "expert"};

    private LibraryFilter() {}

    /** Every equipment value in the list, once each and in A to Z order, for the dropdown. */
    public static List<String> equipmentOptions(List<Exercise> exercises) {
        TreeSet<String> found = new TreeSet<>();
        for (Exercise exercise : exercises) {
            if (exercise.equipment != null && !exercise.equipment.trim().isEmpty()) {
                found.add(exercise.equipment.trim());
            }
        }
        return new ArrayList<>(found);
    }

    /** An empty search or filter means "any". */
    public static boolean matches(Exercise exercise, String search, String bodyPart, String equipment, String level) {
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.US);
        return (needle.isEmpty() || exercise.name.toLowerCase(Locale.US).contains(needle))
                && isAny(bodyPart, exercise.bodyPart)
                && isAny(equipment, exercise.equipment)
                && isAny(level, exercise.level);
    }

    public static List<Exercise> filter(List<Exercise> exercises, String search, String bodyPart,
                                        String equipment, String level) {
        List<Exercise> kept = new ArrayList<>();
        for (Exercise exercise : exercises) {
            if (matches(exercise, search, bodyPart, equipment, level)) {
                kept.add(exercise);
            }
        }
        return kept;
    }

    private static boolean isAny(String wanted, String actual) {
        return wanted == null || wanted.isEmpty() || wanted.equals(actual);
    }
}
