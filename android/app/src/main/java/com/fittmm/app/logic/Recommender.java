package com.fittmm.app.logic;

import com.fittmm.app.data.Target;
import com.fittmm.app.data.Week;
import com.fittmm.app.data.WorkoutPlan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a weekly plan from fixed rules. This is the website's frontend/src/plan/recommend.js
 * in Java; a change to one belongs in the other, and RecommenderTest checks they still agree.
 */
public final class Recommender {
    private Recommender() {}

    public static final String GROWTH = "growth";
    public static final String STRENGTH = "strength";
    public static final int MAX_FOCUS = 3;

    public static final Map<String, String> GOALS = new LinkedHashMap<>();
    public static final Map<String, String> MUSCLES = new LinkedHashMap<>();
    public static final Map<String, String> SPLITS = new LinkedHashMap<>();
    private static final Map<String, int[]> SPLIT_DAYS = new LinkedHashMap<>();
    private static final Map<String, List<Choice>> POOL = new LinkedHashMap<>();

    /** One exercise that can fill a slot for a muscle. */
    public static final class Choice {
        public final String name;
        public final boolean compound;

        Choice(String name, boolean compound) {
            this.name = name;
            this.compound = compound;
        }
    }

    public static final class Item {
        public final String muscle;
        public String name;
        public boolean compound;
        public Target target;
        public boolean picked = true;

        Item(String muscle, String name, boolean compound, Target target) {
            this.muscle = muscle;
            this.name = name;
            this.compound = compound;
            this.target = target;
        }
    }

    public static final class Session {
        public String day;
        public final String title;
        public final List<Item> exercises = new ArrayList<>();
        private final List<String> muscles;

        Session(String day, String title, List<String> muscles) {
            this.day = day;
            this.title = title;
            this.muscles = muscles;
        }
    }

    public static final class Plan {
        public final List<Session> days = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();
    }

    /** A plain-language reason and the study behind it. */
    public static final class Reason {
        public final String text;
        public final String sourceLabel;
        public final String sourceUrl;

        Reason(String text, String sourceLabel, String sourceUrl) {
            this.text = text;
            this.sourceLabel = sourceLabel;
            this.sourceUrl = sourceUrl;
        }
    }

    private static final List<String> UPPER = Arrays.asList("chest", "back", "shoulders", "biceps", "triceps", "abs");
    private static final List<String> LOWER = Arrays.asList("quads", "hamstrings", "glutes", "calves");
    private static final List<String> PUSH = Arrays.asList("chest", "shoulders", "triceps");
    private static final List<String> PULL = Arrays.asList("back", "biceps", "abs");
    private static final List<String> SMALL = Arrays.asList("biceps", "triceps", "calves", "abs");

    static {
        GOALS.put(GROWTH, "Muscle growth");
        GOALS.put(STRENGTH, "Strength");
        for (String id : new String[]{"chest", "back", "shoulders", "biceps", "triceps",
                "quads", "hamstrings", "glutes", "calves", "abs"}) {
            MUSCLES.put(id, Character.toUpperCase(id.charAt(0)) + id.substring(1));
        }
        split("full", "Full body", 2, 3, 4, 5);
        split("upperLower", "Upper / lower", 2, 3, 4, 5, 6);
        split("ppl", "Push / pull / legs", 3, 4, 5, 6);

        // Names match the exercise library. The first one is the default pick.
        pool("chest",
                c("Barbell Bench Press - Medium Grip"),
                c("Incline Dumbbell Press"),
                c("Dumbbell Bench Press"),
                c("Machine Bench Press"),
                i("Incline Cable Flye"),
                i("Butterfly"));
        pool("back",
                c("Bent Over Barbell Row"),
                c("Wide-Grip Lat Pulldown"),
                c("Seated Cable Rows"),
                c("One-Arm Dumbbell Row"),
                c("Pullups"),
                i("Straight-Arm Pulldown"));
        pool("shoulders",
                c("Standing Military Press"),
                i("Side Lateral Raise"),
                c("Dumbbell Shoulder Press"),
                i("Face Pull"),
                c("Machine Shoulder (Military) Press"),
                i("Cable Seated Lateral Raise"));
        pool("biceps",
                i("Barbell Curl"),
                i("Incline Dumbbell Curl"),
                i("Hammer Curls"),
                i("Preacher Curl"));
        pool("triceps",
                i("Triceps Pushdown"),
                i("Cable Rope Overhead Triceps Extension"),
                i("Lying Triceps Press"),
                c("Dips - Triceps Version"));
        pool("quads",
                c("Barbell Squat"),
                c("Leg Press"),
                c("Split Squat with Dumbbells"),
                i("Leg Extensions"),
                c("Front Squat (Clean Grip)"),
                c("Hack Squat"));
        pool("hamstrings",
                c("Romanian Deadlift"),
                i("Lying Leg Curls"),
                i("Seated Leg Curl"),
                c("Stiff-Legged Dumbbell Deadlift"),
                c("Good Morning"));
        pool("glutes",
                c("Barbell Hip Thrust"),
                c("Barbell Glute Bridge"),
                c("Barbell Step Ups"),
                i("One-Legged Cable Kickback"),
                i("Pull Through"),
                c("Dumbbell Step Ups"));
        pool("calves",
                i("Standing Calf Raises"),
                i("Seated Calf Raise"),
                i("Calf Press On The Leg Press Machine"),
                i("Smith Machine Calf Raise"));
        pool("abs",
                i("Cable Crunch"),
                i("Reverse Crunch"),
                i("Ab Crunch Machine"),
                i("Crunches"));
    }

    private static void split(String id, String label, int... days) {
        SPLITS.put(id, label);
        SPLIT_DAYS.put(id, days);
    }

    private static void pool(String muscle, Choice... choices) {
        POOL.put(muscle, Collections.unmodifiableList(Arrays.asList(choices)));
    }

    private static Choice c(String name) {
        return new Choice(name, true);
    }

    private static Choice i(String name) {
        return new Choice(name, false);
    }

    public static int[] daysFor(String split) {
        return SPLIT_DAYS.get(split).clone();
    }

    public static List<Choice> pool(String muscle) {
        return POOL.get(muscle);
    }

    private static String[] weekdays(int count) {
        switch (count) {
            case 2: return new String[]{"Monday", "Thursday"};
            case 3: return new String[]{"Monday", "Wednesday", "Friday"};
            case 4: return new String[]{"Monday", "Tuesday", "Thursday", "Friday"};
            case 5: return new String[]{"Monday", "Tuesday", "Wednesday", "Friday", "Saturday"};
            default: return new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
        }
    }

    private static int overlap(List<String> group, List<String> focus) {
        int n = 0;
        for (String muscle : focus) {
            if (group.contains(muscle)) {
                n++;
            }
        }
        return n;
    }

    /** Which session type goes on each training day. */
    private static List<Session> schedule(String split, int count, List<String> focus) {
        List<String> titles = new ArrayList<>();
        List<List<String>> muscles = new ArrayList<>();
        if ("full".equals(split)) {
            List<String> all = new ArrayList<>(UPPER);
            all.addAll(LOWER);
            titles.add("Full body");
            muscles.add(all);
        } else if ("upperLower".equals(split)) {
            boolean lowerFirst = overlap(LOWER, focus) > overlap(UPPER, focus);
            titles.addAll(lowerFirst ? Arrays.asList("Lower", "Upper") : Arrays.asList("Upper", "Lower"));
            muscles.add(lowerFirst ? LOWER : UPPER);
            muscles.add(lowerFirst ? UPPER : LOWER);
        } else {
            String[] names = {"Push", "Pull", "Legs"};
            List<List<String>> groups = new ArrayList<>();
            groups.add(PUSH);
            groups.add(PULL);
            groups.add(LOWER);
            // Start with the day that covers most of the focus, so it repeats first
            int start = 0;
            for (int n = 1; n < 3; n++) {
                if (overlap(groups.get(n), focus) > overlap(groups.get(start), focus)) {
                    start = n;
                }
            }
            for (int n = 0; n < 3; n++) {
                titles.add(names[(start + n) % 3]);
                muscles.add(groups.get((start + n) % 3));
            }
        }
        List<Session> sessions = new ArrayList<>();
        String[] days = weekdays(count);
        for (int n = 0; n < count; n++) {
            sessions.add(new Session(days[n], titles.get(n % titles.size()), muscles.get(n % muscles.size())));
        }
        return sessions;
    }

    /** Splits a day's sets for one muscle into exercises of 2 to 4 sets. */
    private static int[] chunk(int total) {
        int parts = (total + 3) / 4;
        int[] out = new int[parts];
        for (int n = 0; n < parts; n++) {
            out[n] = total / parts + (n < total % parts ? 1 : 0);
        }
        return out;
    }

    private static Target prescription(String goal, boolean compound, int sets) {
        if (STRENGTH.equals(goal)) {
            if (compound) {
                return new Target(sets, 4, 6, 180, "Use at least 80% of your 1-rep max. When all " + sets
                        + " sets reach 6 clean reps, add 5 lb (2.5 kg) and go back to 4.");
            }
            return new Target(sets, 8, 12, 90,
                    "When all " + sets + " sets reach 12 reps, add the smallest weight step and go back to 8.");
        }
        int reps = compound ? 6 : 10;
        int max = compound ? 10 : 15;
        return new Target(sets, reps, max, compound ? 120 : 90, "Stop with 1–3 reps left in the tank. When all "
                + sets + " sets reach " + max + " reps, add the smallest weight step and go back to " + reps + ".");
    }

    public static Plan recommend(String goal, String split, int days, List<String> focus) {
        int[] allowed = SPLIT_DAYS.get(split);
        boolean fits = false;
        for (int n = 0; allowed != null && n < allowed.length; n++) {
            fits |= allowed[n] == days;
        }
        if (!fits) {
            throw new IllegalArgumentException("That split doesn't work with that number of days.");
        }
        Plan plan = new Plan();
        plan.days.addAll(schedule(split, days, focus));
        Map<String, Integer> used = new LinkedHashMap<>();   // muscle -> picks so far, to rotate the pool

        List<String> ordered = new ArrayList<>(focus);
        for (String muscle : MUSCLES.keySet()) {
            if (!focus.contains(muscle)) {
                ordered.add(muscle);
            }
        }
        for (String muscle : ordered) {
            boolean isFocus = focus.contains(muscle);
            List<Session> open = new ArrayList<>();
            for (Session session : plan.days) {
                if (session.muscles.contains(muscle)) {
                    open.add(session);
                }
            }
            if (open.isEmpty()) {
                continue;
            }
            int wanted = isFocus ? 3 : SMALL.contains(muscle) ? 1 : 2;
            // Emptiest days first keeps the sessions about the same length
            Collections.sort(open, new Comparator<Session>() {
                @Override
                public int compare(Session a, Session b) {
                    return Integer.compare(a.exercises.size(), b.exercises.size());
                }
            });
            List<Session> chosen = open.subList(0, Math.min(wanted, open.size()));

            int perDay;
            if (GROWTH.equals(goal)) {
                perDay = isFocus ? Math.min(10, (12 + chosen.size() - 1) / chosen.size()) : 3;
            } else if (isFocus) {
                perDay = chosen.size() == 1 ? 6 : 3;
            } else {
                perDay = SMALL.contains(muscle) ? 2 : 3;
            }

            for (Session session : plan.days) {
                if (!chosen.contains(session)) {
                    continue;
                }
                for (int sets : chunk(perDay)) {
                    int n = used.containsKey(muscle) ? used.get(muscle) : 0;
                    used.put(muscle, n + 1);
                    List<Choice> pool = POOL.get(muscle);
                    // Next in the rotation that isn't already in this session
                    for (int k = 0; k < pool.size(); k++) {
                        Choice choice = pool.get((n + k) % pool.size());
                        if (!has(session, choice.name)) {
                            session.exercises.add(new Item(muscle, choice.name, choice.compound,
                                    prescription(goal, choice.compound, sets)));
                            break;
                        }
                    }
                }
            }

            if (isFocus && chosen.size() == 1) {
                plan.notes.add(MUSCLES.get(muscle) + " is only trained once a week with this split. More days or "
                        + "another split would let you train it twice, which helps strength in particular.");
            }
        }

        // Focus work first, then compound lifts, then the rest, with abs last
        final List<String> first = focus;
        for (Session session : plan.days) {
            Collections.sort(session.exercises, new Comparator<Item>() {
                private int rank(Item e) {
                    return first.contains(e.muscle) ? 0 : "abs".equals(e.muscle) ? 3 : e.compound ? 1 : 2;
                }

                @Override
                public int compare(Item a, Item b) {
                    int byRank = Integer.compare(rank(a), rank(b));
                    return byRank != 0 ? byRank : Boolean.compare(b.compound, a.compound);
                }
            });
            int total = 0;
            for (Item item : session.exercises) {
                total += item.target.sets;
            }
            if (total > 25) {
                plan.notes.add(session.day + " is a long session. Drop an exercise or add a training day if it's too much.");
            }
        }
        return plan;
    }

    public static boolean has(Session session, String name) {
        for (Item item : session.exercises) {
            if (item.name.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Another exercise for the same muscle. A compound and an isolation move need different reps and rest. */
    public static void swap(String goal, Item item, String name) {
        for (Choice next : POOL.get(item.muscle)) {
            if (!next.name.equals(name)) {
                continue;
            }
            if (next.compound != item.compound) {
                item.target = prescription(goal, next.compound, item.target.sets == null ? 3 : item.target.sets);
            }
            item.name = next.name;
            item.compound = next.compound;
        }
    }

    /** Sets aimed directly at each muscle across the week, counting the kept exercises. */
    public static Map<String, Integer> weeklySets(Plan plan) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String muscle : MUSCLES.keySet()) {
            for (Session session : plan.days) {
                for (Item item : session.exercises) {
                    if (item.picked && item.muscle.equals(muscle) && item.target.sets != null) {
                        out.put(muscle, (out.containsKey(muscle) ? out.get(muscle) : 0) + item.target.sets);
                    }
                }
            }
        }
        return out;
    }

    private static Integer within(Integer value, int min, int max) {
        return value == null ? null : Math.max(min, Math.min(max, value));
    }

    /** The kept exercises as a saveable week, with typed numbers held to the API's limits. */
    public static WorkoutPlan toWeek(Plan plan, String goal, String split, List<String> focus) {
        WorkoutPlan week = new WorkoutPlan();
        week.name = GOALS.get(goal) + " · " + SPLITS.get(split);
        StringBuilder about = new StringBuilder();
        for (Map.Entry<String, String> muscle : MUSCLES.entrySet()) {
            if (focus.contains(muscle.getKey())) {
                about.append(about.length() == 0 ? "Focus: " : ", ").append(muscle.getValue());
            }
        }
        week.description = (about.length() == 0 ? "" : about + " · ") + plan.days.size() + " days a week";
        for (String day : Week.DAYS) {
            week.days.put(day, new ArrayList<String>());
        }
        for (Session session : plan.days) {
            for (Item item : session.exercises) {
                if (!item.picked) {
                    continue;
                }
                week.days.get(session.day).add(item.name);
                Target typed = item.target;
                Target target = new Target(within(typed.sets, 1, 20), within(typed.reps, 1, 100),
                        within(typed.repsMax, 1, 100), within(typed.restSeconds, 0, 600), typed.progression);
                if (target.reps != null && target.repsMax != null && target.repsMax < target.reps) {
                    target.repsMax = target.reps;
                }
                week.setTarget(session.day, item.name, target);
            }
        }
        return week;
    }

    public static List<Reason> reasons(String goal) {
        if (STRENGTH.equals(goal)) {
            return Arrays.asList(
                    new Reason("Strength improves most with heavy loads (80% of your 1-rep max or more) for 2–3 sets, at least twice a week, with the key lifts early in the session.",
                            "American College of Sports Medicine position stand, 2026",
                            "https://pmc.ncbi.nlm.nih.gov/articles/PMC12965823/"),
                    new Reason("Heavier loads build more 1-rep-max strength than light ones.",
                            "Schoenfeld et al., 2017: light vs. heavy loads",
                            "https://pubmed.ncbi.nlm.nih.gov/28834797/"),
                    new Reason("Training a lift more often tends to add strength, with smaller returns each time.",
                            "Pelland et al., 2026: weekly sets and frequency",
                            "https://link.springer.com/article/10.1007/s40279-025-02344-w"),
                    new Reason("Once you hit the top of the rep range, add weight. Adding reps and adding weight both work.",
                            "Plotkin et al., 2022: adding weight vs. adding reps",
                            "https://peerj.com/articles/14142"),
                    new Reason("Your split is your choice: when weekly sets are the same, split and full-body routines build similar strength and size.",
                            "Ramos-Campo et al., 2024: split vs. full-body",
                            "https://pubmed.ncbi.nlm.nih.gov/38595233/")
            );
        }
        return Arrays.asList(
                    new Reason("Muscle growth is greater with 10 or more weekly sets per muscle, so each focus muscle gets at least that.",
                            "American College of Sports Medicine position stand, 2026",
                            "https://pmc.ncbi.nlm.nih.gov/articles/PMC12965823/"),
                    new Reason("More weekly sets keep adding size, with smaller returns each time, so the other muscles get a moderate amount.",
                            "Pelland et al., 2026: weekly sets and frequency",
                            "https://link.springer.com/article/10.1007/s40279-025-02344-w"),
                    new Reason("Light and heavy weights both build muscle when you work hard, so these rep ranges are moderate and comfortable to recover from.",
                            "Schoenfeld et al., 2017: light vs. heavy loads",
                            "https://pubmed.ncbi.nlm.nih.gov/28834797/"),
                    new Reason("Resting more than a minute between sets may help growth slightly.",
                            "Singer et al., 2024: rest between sets",
                            "https://www.frontiersin.org/journals/sports-and-active-living/articles/10.3389/fspor.2024.1429789/full"),
                    new Reason("Once you hit the top of the rep range, add weight. Adding reps and adding weight both work.",
                            "Plotkin et al., 2022: adding weight vs. adding reps",
                            "https://peerj.com/articles/14142"),
                    new Reason("Your split is your choice: when weekly sets are the same, split and full-body routines build similar strength and size.",
                            "Ramos-Campo et al., 2024: split vs. full-body",
                            "https://pubmed.ncbi.nlm.nih.gov/38595233/")
        );
    }
}
