package com.fittmm.app.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WorkoutPlan {
    public String name = "";
    public String description = "";
    public Map<String, List<String>> days = new LinkedHashMap<>();

    /** Targets by day and exercise; only rows that have one are here. */
    public Map<String, Target> targets = new LinkedHashMap<>();

    private static String key(String day, String exercise) {
        return day + "|" + exercise.trim().toLowerCase(Locale.US);
    }

    public Target target(String day, String exercise) {
        return targets.get(key(day, exercise));
    }

    public void setTarget(String day, String exercise, Target target) {
        if (target == null || target.isEmpty()) {
            targets.remove(key(day, exercise));
        } else {
            targets.put(key(day, exercise), target);
        }
    }

    public boolean hasSelections() {
        for (List<String> list : days.values()) {
            if (list != null && !list.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public WorkoutPlan normalized() {
        WorkoutPlan copy = new WorkoutPlan();
        String trimmed = name == null ? "" : name.trim();
        copy.name = trimmed.isEmpty() ? "My plan" : trimmed;
        copy.description = description == null ? "" : description.trim();
        for (String day : Week.DAYS) {
            List<String> existing = days.get(day);
            copy.days.put(day, existing == null ? new ArrayList<String>() : new ArrayList<>(existing));
        }
        for (Map.Entry<String, Target> entry : targets.entrySet()) {
            copy.targets.put(entry.getKey(), entry.getValue().copy());
        }
        return copy;
    }

    public String toJson() {
        return WorkoutPlanCodec.toJson(this);
    }

    public static WorkoutPlan fromJson(String json) {
        return WorkoutPlanCodec.fromJson(json);
    }
}
