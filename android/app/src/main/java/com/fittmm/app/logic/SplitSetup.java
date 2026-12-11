package com.fittmm.app.logic;

import com.fittmm.app.data.WorkoutPlan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the user chose in the split picker, and the plan that follows from it. */
public final class SplitSetup {
    public static final String NONE = "none";
    public static final String CUSTOM = "custom";
    public static final int MAX_CUSTOM_DAYS = 7;

    public static final class CustomDay {
        public String name = "";
        /** In the order they were ticked, which sets the order of the exercises. */
        public final List<String> groups = new ArrayList<>();
    }

    public static final class Preview {
        public List<SplitPlans.Day> days;
        public Map<String, Integer> assignment;
        public Map<String, List<String>> selectedByDay;
        public Map<String, Double> weeklySets;
        /** Split days that aren't on any weekday. */
        public final List<String> unscheduled = new ArrayList<>();
        /** False while a day that's on a weekday has no muscles. */
        public boolean ready = true;
    }

    public String splitId = NONE;
    public String equipment = SplitPlans.GYM;
    public final List<CustomDay> customDays = new ArrayList<>();
    /** The user's own choice of split day, by weekday. */
    public final Map<String, Integer> overrides = new LinkedHashMap<>();

    public SplitSetup() {
        customDays.add(new CustomDay());
    }

    // A weekday choice only makes sense for the days it was made for, so the
    // choices are cleared whenever the list of days changes
    public void changeSplit(String id) {
        if (id.equals(splitId)) return;
        splitId = id;
        overrides.clear();
    }

    public void addDay() {
        if (customDays.size() >= MAX_CUSTOM_DAYS) return;
        customDays.add(new CustomDay());
        overrides.clear();
    }

    public void removeDay(int index) {
        if (customDays.size() <= 1) return;
        customDays.remove(index);
        overrides.clear();
    }

    public void toggleGroup(int index, String group) {
        List<String> groups = customDays.get(index).groups;
        if (!groups.remove(group)) groups.add(group);
    }

    /** The suggestion for these weekdays, or null when the user builds the plan by hand. */
    public Preview preview(List<String> weekdays) {
        if (NONE.equals(splitId)) return null;
        Preview preview = new Preview();
        if (CUSTOM.equals(splitId)) {
            preview.days = new ArrayList<>();
            for (int i = 0; i < customDays.size(); i++) {
                CustomDay day = customDays.get(i);
                String name = day.name.trim().isEmpty() ? "Day " + (i + 1) : day.name.trim();
                preview.days.add(SplitPlans.buildCustomDay(name, day.groups));
            }
        } else {
            preview.days = SplitPlans.SPLITS.get(splitId).days;
        }
        preview.assignment = SplitPlans.assignDays(weekdays, preview.days.size(), overrides);
        Set<Integer> used = new LinkedHashSet<>(preview.assignment.values());
        for (int i = 0; i < preview.days.size(); i++) {
            if (!used.contains(i)) preview.unscheduled.add(preview.days.get(i).name);
        }
        for (int i : used) {
            if (preview.days.get(i).slots.isEmpty()) preview.ready = false;
        }
        SplitPlans.Suggestion suggestion = SplitPlans.suggest(preview.days, preview.assignment, equipment);
        preview.selectedByDay = suggestion.selectedByDay;
        preview.weeklySets = suggestion.weeklySets;
        return preview;
    }

    /** What the list of split days calls one of them. */
    public String optionLabel(Preview preview, int index) {
        String name = preview.days.get(index).name;
        boolean named = CUSTOM.equals(splitId) && !customDays.get(index).name.trim().isEmpty();
        return named ? "Day " + (index + 1) + ": " + name : name;
    }

    /**
     * Names the plan and puts the suggested exercises on its days. Sets and reps are only
     * guidance on screen, so no targets are added.
     */
    public void fill(WorkoutPlan plan, String typedName) {
        String name = typedName.trim();
        Preview preview = preview(new ArrayList<>(plan.days.keySet()));
        if (name.isEmpty()) {
            if (preview == null) {
                name = "My plan";
            } else {
                name = CUSTOM.equals(splitId) ? "Custom" : SplitPlans.SPLITS.get(splitId).label;
            }
        }
        plan.name = name;
        if (preview == null) return;
        for (Map.Entry<String, List<String>> day : preview.selectedByDay.entrySet()) {
            plan.days.put(day.getKey(), new ArrayList<>(day.getValue()));
        }
    }
}
