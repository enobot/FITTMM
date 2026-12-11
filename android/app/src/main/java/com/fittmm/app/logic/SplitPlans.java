package com.fittmm.app.logic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rules behind the suggested split plans. This is the website's frontend/src/utils/splitPlans.js
 * in Java; a change to one belongs in the other, and SplitPlansTest checks they still agree.
 */
public final class SplitPlans {
    private SplitPlans() {}

    public static final int SETS = 3;
    public static final String REPS = "8–12";

    public static final String GYM = "gym";
    public static final String DUMBBELL = "dumbbell";
    public static final String BODYWEIGHT = "bodyweight";

    public static final Map<String, String> EQUIPMENT = new LinkedHashMap<>();
    public static final Map<String, Slot> SLOTS = new LinkedHashMap<>();
    public static final Map<String, Split> SPLITS = new LinkedHashMap<>();
    public static final Map<String, List<String>> CUSTOM_GROUPS = new LinkedHashMap<>();

    /** The main muscle and helper muscles of one exercise or slot. */
    private static final class Muscles {
        final String main;
        final List<String> helpers;

        Muscles(String main, String... helpers) {
            this.main = main;
            this.helpers = Arrays.asList(helpers);
        }
    }

    /** One thing a workout day needs, with a short list of exercises per kind of equipment. */
    public static final class Slot {
        private final Muscles muscles;
        private final List<String> gym;
        private final List<String> dumbbell;
        private final List<String> bodyweight;

        private Slot(Muscles muscles, List<String> gym, List<String> dumbbell, List<String> bodyweight) {
            this.muscles = muscles;
            this.gym = gym;
            this.dumbbell = dumbbell;
            this.bodyweight = bodyweight;
        }

        public List<String> options(String equipment) {
            if (DUMBBELL.equals(equipment)) return dumbbell;
            if (BODYWEIGHT.equals(equipment)) return bodyweight;
            return gym;
        }
    }

    public static final class Day {
        public final String name;
        public final List<String> slots;

        Day(String name, List<String> slots) {
            this.name = name;
            this.slots = slots;
        }
    }

    public static final class Split {
        public final String label;
        public final List<Day> days;

        private Split(String label, Day... days) {
            this.label = label;
            this.days = Arrays.asList(days);
        }
    }

    public static final class Suggestion {
        public final Map<String, List<String>> selectedByDay = new LinkedHashMap<>();
        public final Map<String, Double> weeklySets = new LinkedHashMap<>();

        private void addSets(String muscle, double amount) {
            Double total = weeklySets.get(muscle);
            weeklySets.put(muscle, (total == null ? 0 : total) + amount);
        }
    }

    // Some picks work other muscles than their slot is for, so those are counted by
    // what the exercise really does
    private static final Map<String, Muscles> EXERCISE_MUSCLES = new LinkedHashMap<>();

    private static List<String> list(String... names) {
        return Arrays.asList(names);
    }

    private static void slot(String id, Muscles muscles, List<String> gym, List<String> dumbbell,
                             List<String> bodyweight) {
        SLOTS.put(id, new Slot(muscles, gym, dumbbell, bodyweight));
    }

    private static Day day(String name, String... slots) {
        return new Day(name, list(slots));
    }

    static {
        EQUIPMENT.put(GYM, "Full gym");
        EQUIPMENT.put(DUMBBELL, "Dumbbells and a bench");
        EQUIPMENT.put(BODYWEIGHT, "Bodyweight and a pull-up bar");

        slot("chestPress", new Muscles("Chest", "Triceps", "Shoulders"),
                list("Barbell Bench Press - Medium Grip", "Dumbbell Bench Press"),
                list("Dumbbell Bench Press"),
                list("Pushups", "Push-Up Wide"));
        slot("inclinePress", new Muscles("Chest", "Shoulders", "Triceps"),
                list("Barbell Incline Bench Press - Medium Grip", "Incline Dumbbell Press"),
                list("Incline Dumbbell Press"),
                list("Decline Push-Up"));
        slot("chestFly", new Muscles("Chest"),
                list("Cable Crossover", "Dumbbell Flyes"),
                list("Dumbbell Flyes"),
                list("Push-Up Wide"));
        slot("row", new Muscles("Back", "Biceps"),
                list("Bent Over Barbell Row", "Seated Cable Rows"),
                list("One-Arm Dumbbell Row", "Bent Over Two-Dumbbell Row"),
                list("Inverted Row"));
        slot("verticalPull", new Muscles("Back", "Biceps"),
                list("Wide-Grip Lat Pulldown", "Pullups"),
                list("Dumbbell Incline Row"),
                list("Pullups", "Chin-Up"));
        slot("shoulderPress", new Muscles("Shoulders", "Triceps"),
                list("Barbell Shoulder Press", "Dumbbell Shoulder Press"),
                list("Dumbbell Shoulder Press"),
                list("Push-Ups With Feet Elevated"));
        slot("sideRaise", new Muscles("Shoulders"),
                list("Side Lateral Raise"),
                list("Side Lateral Raise", "Seated Side Lateral Raise"),
                list());
        slot("rearDelt", new Muscles("Shoulders", "Back"),
                list("Face Pull", "Reverse Flyes"),
                list("Reverse Flyes"),
                list());
        slot("curl", new Muscles("Biceps"),
                list("Barbell Curl", "Dumbbell Bicep Curl"),
                list("Dumbbell Bicep Curl", "Incline Dumbbell Curl"),
                list("Chin-Up"));
        slot("hammerCurl", new Muscles("Biceps"),
                list("Hammer Curls"),
                list("Hammer Curls"),
                list());
        slot("triceps", new Muscles("Triceps"),
                list("Triceps Pushdown", "Dips - Triceps Version"),
                list("Standing Dumbbell Triceps Extension"),
                list("Bench Dips", "Push-Ups - Close Triceps Position"));
        slot("squat", new Muscles("Quads", "Glutes"),
                list("Barbell Squat", "Leg Press"),
                list("Dumbbell Squat"),
                list("Bodyweight Squat"));
        slot("hinge", new Muscles("Hamstrings", "Glutes", "Back"),
                list("Romanian Deadlift", "Barbell Deadlift"),
                list("Stiff-Legged Dumbbell Deadlift"),
                list("Single Leg Glute Bridge"));
        slot("lunge", new Muscles("Quads", "Glutes"),
                list("Barbell Lunge", "Split Squat with Dumbbells"),
                list("Dumbbell Lunges", "Split Squat with Dumbbells"),
                list("Bodyweight Walking Lunge"));
        slot("legCurl", new Muscles("Hamstrings"),
                list("Lying Leg Curls"),
                list(),
                list("Floor Glute-Ham Raise"));
        slot("calf", new Muscles("Calves"),
                list("Standing Calf Raises"),
                list("Standing Dumbbell Calf Raise"),
                list());
        slot("hipThrust", new Muscles("Glutes", "Hamstrings"),
                list("Barbell Hip Thrust"),
                list("Butt Lift (Bridge)"),
                list("Butt Lift (Bridge)", "Single Leg Glute Bridge"));
        slot("core", new Muscles("Core"),
                list("Plank", "Crunches"),
                list("Plank", "Crunches"),
                list("Plank", "Crunches"));
        slot("legRaise", new Muscles("Core"),
                list("Hanging Leg Raise"),
                list("Crunches"),
                list("Hanging Leg Raise"));

        EXERCISE_MUSCLES.put("Push-Ups With Feet Elevated", new Muscles("Chest", "Shoulders", "Triceps"));
        EXERCISE_MUSCLES.put("Single Leg Glute Bridge", new Muscles("Glutes", "Hamstrings"));
        EXERCISE_MUSCLES.put("Butt Lift (Bridge)", new Muscles("Glutes", "Hamstrings"));
        EXERCISE_MUSCLES.put("Chin-Up", new Muscles("Back", "Biceps"));

        SPLITS.put("fullBody", new Split("Full body",
                day("Full body A", "squat", "chestPress", "row", "sideRaise", "core"),
                day("Full body B", "hinge", "shoulderPress", "verticalPull", "lunge", "curl", "triceps")));
        SPLITS.put("upperLower", new Split("Upper / Lower",
                day("Upper", "chestPress", "row", "shoulderPress", "verticalPull", "curl", "triceps"),
                day("Lower", "squat", "hinge", "lunge", "legCurl", "calf", "core")));
        SPLITS.put("ppl", new Split("Push / Pull / Legs",
                day("Push", "chestPress", "inclinePress", "shoulderPress", "sideRaise", "triceps"),
                day("Pull", "verticalPull", "row", "rearDelt", "curl"),
                day("Legs", "squat", "hinge", "lunge", "legCurl", "calf")));
        SPLITS.put("bodyPart", new Split("Body part",
                day("Chest", "chestPress", "inclinePress", "chestFly"),
                day("Back", "verticalPull", "row", "hinge"),
                day("Legs", "squat", "lunge", "legCurl", "calf"),
                day("Shoulders", "shoulderPress", "sideRaise", "rearDelt"),
                day("Arms", "curl", "hammerCurl", "triceps")));

        CUSTOM_GROUPS.put("Chest", list("chestPress", "inclinePress"));
        CUSTOM_GROUPS.put("Back", list("row", "verticalPull"));
        CUSTOM_GROUPS.put("Shoulders", list("shoulderPress", "sideRaise"));
        CUSTOM_GROUPS.put("Arms", list("curl", "triceps"));
        CUSTOM_GROUPS.put("Legs", list("squat", "hinge", "calf"));
        CUSTOM_GROUPS.put("Glutes", list("hipThrust", "lunge"));
        CUSTOM_GROUPS.put("Core", list("core", "legRaise"));
    }

    /** A custom day is the slots of every ticked muscle group, in the order they were ticked. */
    public static Day buildCustomDay(String name, List<String> groups) {
        List<String> slots = new ArrayList<>();
        for (String group : groups) {
            List<String> own = CUSTOM_GROUPS.get(group);
            if (own != null) slots.addAll(own);
        }
        return new Day(name, slots);
    }

    /**
     * Fills the ticked weekdays with the split's days in order, starting over when there are
     * more weekdays than split days. The user's own choice wins.
     */
    public static Map<String, Integer> assignDays(List<String> weekdays, int dayCount,
                                                  Map<String, Integer> overrides) {
        Map<String, Integer> assignment = new LinkedHashMap<>();
        for (int position = 0; position < weekdays.size(); position++) {
            Integer chosen = overrides.get(weekdays.get(position));
            boolean usable = chosen != null && chosen >= 0 && chosen < dayCount;
            assignment.put(weekdays.get(position), usable ? chosen : position % dayCount);
        }
        return assignment;
    }

    public static Suggestion suggest(List<Day> days, Map<String, Integer> assignment, String equipment) {
        Suggestion result = new Suggestion();
        Map<Integer, Integer> timesUsed = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : assignment.entrySet()) {
            int dayIndex = entry.getValue();
            Integer used = timesUsed.get(dayIndex);
            int repeat = used == null ? 0 : used;
            timesUsed.put(dayIndex, repeat + 1);
            List<String> picked = new ArrayList<>();

            for (String slotId : days.get(dayIndex).slots) {
                Slot slot = SLOTS.get(slotId);
                List<String> options = slot.options(equipment);
                // Start at a different exercise on a repeated day, then skip any
                // that's already on this day
                for (int step = 0; step < options.size(); step++) {
                    String name = options.get((repeat + step) % options.size());
                    if (!picked.contains(name)) {
                        picked.add(name);
                        Muscles muscles = EXERCISE_MUSCLES.containsKey(name)
                                ? EXERCISE_MUSCLES.get(name) : slot.muscles;
                        result.addSets(muscles.main, SETS);
                        for (String helper : muscles.helpers) result.addSets(helper, SETS / 2.0);
                        break;
                    }
                }
            }
            result.selectedByDay.put(entry.getKey(), picked);
        }
        return result;
    }

    /** "6" or "4.5", the way the website shows it. */
    public static String formatSets(double sets) {
        return sets == Math.rint(sets) ? String.valueOf((long) sets) : String.valueOf(sets);
    }
}
