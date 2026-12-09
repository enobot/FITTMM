package com.fittmm.app.data;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Training volume (reps x weight, in pounds) from the logged workouts.
 *
 * This used to run on the server (backend/core/volume.py). Now that workouts
 * stay on the phone, I do the same math here and return the same JSON, so
 * the volume screen didn't have to change.
 */
public final class LocalVolume {
    private static final long DAY_MS = 86_400_000L;

    private LocalVolume() {}

    /** Tells me which body part an exercise works, or null when I don't know. */
    public interface BodyParts {
        @Nullable
        String bodyPartOf(String exerciseName);
    }

    /** One logged workout: the payload the record screen saved, and when it was saved. */
    public static final class Logged {
        final JSONObject payload;
        final String loggedAt;

        public Logged(JSONObject payload, String loggedAt) {
            this.payload = payload;
            this.loggedAt = loggedAt;
        }
    }

    // ---------- Days ----------
    // minSdk 24 doesn't have java.time, so I count days since 1970-01-01 instead.

    /** "2026-10-27" -> days since 1970-01-01, or null if it isn't a date. */
    @Nullable
    public static Long dayNumber(@Nullable String isoDay) {
        if (!ApiJson.isIsoDay(isoDay)) {
            return null;
        }
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        format.setLenient(false);
        try {
            return format.parse(isoDay.substring(0, 10)).getTime() / DAY_MS;
        } catch (ParseException error) {
            return null;
        }
    }

    public static String isoDay(long dayNumber) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(dayNumber * DAY_MS);
    }

    /** Weeks start on Sunday, matching the weekly plan. 1970-01-01 was a Thursday. */
    static long weekStart(long day) {
        long sundayBased = Math.floorMod(day + 4, 7L);
        return day - sundayBased;
    }

    /**
     * The calendar day a workout happened. Newer workouts carry local_date;
     * older ones only have a UTC time, so I shift it by the phone's offset
     * (minutes behind UTC, like JavaScript's getTimezoneOffset).
     */
    @Nullable
    static Long sessionDay(JSONObject payload, @Nullable String loggedAt, int tzOffsetMinutes) {
        Long local = dayNumber(payload.optString("local_date", ""));
        if (local != null) {
            return local;
        }
        long when = ApiJson.parseInstant(payload.optString("date", ""));
        if (when <= 0) {
            when = ApiJson.parseInstant(loggedAt == null ? "" : loggedAt);
        }
        if (when <= 0) {
            return null;
        }
        return Math.floorDiv(when - tzOffsetMinutes * 60_000L, DAY_MS);
    }

    /** Epley's formula. */
    static double estimatedOneRepMax(double weight, int reps) {
        if (weight <= 0 || reps <= 0) {
            return 0;
        }
        if (reps == 1) {
            return weight;
        }
        return weight * (1 + reps / 30.0);
    }

    private static double number(Object value) {
        double n;
        if (value instanceof Number) {
            n = ((Number) value).doubleValue();
        } else {
            try {
                n = Double.parseDouble(String.valueOf(value));
            } catch (NumberFormatException error) {
                return 0;
            }
        }
        // Drop NaN and negatives
        return Double.isNaN(n) || n < 0 ? 0 : n;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    // ---------- The summary ----------

    private static final class ExerciseStats {
        String name;
        String bodyPart;
        double volume;
        int sets;
        int reps;
        double bestWeight;
        int bestSetReps;
        double estimatedOneRepMax;
    }

    private static final class Row {
        final String name;
        final int reps;
        final double weight;

        Row(String name, int reps, double weight) {
            this.name = name;
            this.reps = reps;
            this.weight = weight;
        }
    }

    public static JSONObject compute(List<Logged> sessions, BodyParts bodyParts, int days, long today,
                                     int tzOffsetMinutes) throws JSONException {
        long start = today - (days - 1);
        long thisWeekStart = weekStart(today);
        long lastWeekStart = thisWeekStart - 7;

        Map<Long, Double> daily = new HashMap<>();
        Map<Long, Double> weeklyVolume = new HashMap<>();
        Map<Long, Integer> weeklyWorkouts = new HashMap<>();
        Map<String, ExerciseStats> byExercise = new LinkedHashMap<>();
        Map<String, double[]> byPart = new LinkedHashMap<>();   // {volume, sets}
        Map<String, String> partCache = new HashMap<>();
        double totalVolume = 0;
        int workouts = 0;
        int totalSets = 0;
        int totalReps = 0;
        double thisWeek = 0;
        double lastWeek = 0;

        for (Logged logged : sessions) {
            if (logged.payload == null) {
                continue;
            }
            Long day = sessionDay(logged.payload, logged.loggedAt, tzOffsetMinutes);
            if (day == null || day > today) {
                continue;
            }

            double sessionVolume = 0;
            List<Row> rows = new ArrayList<>();
            JSONArray exercises = logged.payload.optJSONArray("exercises");
            for (int e = 0; exercises != null && e < exercises.length(); e++) {
                JSONObject exercise = exercises.optJSONObject(e);
                if (exercise == null) {
                    continue;
                }
                // Same order as the server: name, then exercise, then "Workout"
                String name = exercise.optString("name", "");
                if (name.isEmpty() || exercise.isNull("name")) {
                    name = exercise.isNull("exercise") ? "" : exercise.optString("exercise", "");
                }
                name = name.trim();
                if (name.isEmpty()) {
                    name = "Workout";
                }
                JSONArray sets = exercise.optJSONArray("sets");
                for (int s = 0; sets != null && s < sets.length(); s++) {
                    JSONObject set = sets.optJSONObject(s);
                    if (set == null) {
                        continue;
                    }
                    int reps = (int) number(set.opt("reps"));
                    double weight = number(set.has("weightLbs") ? set.opt("weightLbs") : set.opt("weight"));
                    if (reps <= 0) {
                        continue;
                    }
                    rows.add(new Row(name, reps, weight));
                    sessionVolume += reps * weight;
                }
            }
            if (rows.isEmpty()) {
                continue;
            }

            if (day >= thisWeekStart) {
                thisWeek += sessionVolume;
            } else if (day >= lastWeekStart) {
                lastWeek += sessionVolume;
            }
            if (day < start) {
                continue;
            }

            workouts += 1;
            totalVolume += sessionVolume;
            daily.put(day, daily.getOrDefault(day, 0.0) + sessionVolume);
            long week = weekStart(day);
            weeklyVolume.put(week, weeklyVolume.getOrDefault(week, 0.0) + sessionVolume);
            weeklyWorkouts.put(week, weeklyWorkouts.getOrDefault(week, 0) + 1);

            for (Row row : rows) {
                totalSets += 1;
                totalReps += row.reps;
                String key = row.name.toLowerCase(Locale.US);
                ExerciseStats stats = byExercise.get(key);
                if (stats == null) {
                    stats = new ExerciseStats();
                    stats.name = row.name;
                    if (!partCache.containsKey(key)) {
                        partCache.put(key, bodyParts.bodyPartOf(row.name));
                    }
                    stats.bodyPart = partCache.get(key);
                    byExercise.put(key, stats);
                }
                stats.volume += row.reps * row.weight;
                stats.sets += 1;
                stats.reps += row.reps;
                if (row.weight > stats.bestWeight
                        || (row.weight == stats.bestWeight && row.reps > stats.bestSetReps)) {
                    stats.bestWeight = row.weight;
                    stats.bestSetReps = row.reps;
                }
                stats.estimatedOneRepMax = Math.max(stats.estimatedOneRepMax, estimatedOneRepMax(row.weight, row.reps));
                String part = stats.bodyPart == null ? "other" : stats.bodyPart;
                double[] partTotals = byPart.get(part);
                if (partTotals == null) {
                    partTotals = new double[2];
                    byPart.put(part, partTotals);
                }
                partTotals[0] += row.reps * row.weight;
                partTotals[1] += 1;
            }
        }

        JSONArray weekly = new JSONArray();
        for (long week = weekStart(start); week <= thisWeekStart; week += 7) {
            weekly.put(new JSONObject()
                    .put("week_start", isoDay(week))
                    .put("volume", round1(weeklyVolume.getOrDefault(week, 0.0)))
                    .put("workouts", weeklyWorkouts.getOrDefault(week, 0)));
        }

        JSONArray dailyJson = new JSONArray();
        for (int i = 0; i < days; i++) {
            long day = start + i;
            dailyJson.put(new JSONObject()
                    .put("date", isoDay(day))
                    .put("volume", round1(daily.getOrDefault(day, 0.0))));
        }

        // Biggest volume first, like the server
        List<ExerciseStats> exerciseList = new ArrayList<>(byExercise.values());
        Collections.sort(exerciseList, (a, b) -> Double.compare(round1(b.volume), round1(a.volume)));
        JSONArray exercisesJson = new JSONArray();
        for (ExerciseStats s : exerciseList) {
            exercisesJson.put(new JSONObject()
                    .put("name", s.name)
                    .put("body_part", s.bodyPart == null ? JSONObject.NULL : s.bodyPart)
                    .put("volume", round1(s.volume))
                    .put("sets", s.sets)
                    .put("reps", s.reps)
                    .put("best_weight", s.bestWeight)
                    .put("best_set_reps", s.bestSetReps)
                    .put("estimated_1rm", round1(s.estimatedOneRepMax)));
        }

        List<Map.Entry<String, double[]>> partList = new ArrayList<>(byPart.entrySet());
        Collections.sort(partList, (a, b) -> Double.compare(round1(b.getValue()[0]), round1(a.getValue()[0])));
        JSONArray partsJson = new JSONArray();
        for (Map.Entry<String, double[]> part : partList) {
            partsJson.put(new JSONObject()
                    .put("body_part", part.getKey())
                    .put("volume", round1(part.getValue()[0]))
                    .put("sets", (int) part.getValue()[1]));
        }

        return new JSONObject()
                .put("days", days)
                .put("total_volume", round1(totalVolume))
                .put("workouts", workouts)
                .put("sets", totalSets)
                .put("reps", totalReps)
                .put("this_week", round1(thisWeek))
                .put("last_week", round1(lastWeek))
                .put("daily", dailyJson)
                .put("weekly", weekly)
                .put("by_exercise", exercisesJson)
                .put("by_body_part", partsJson);
    }
}
