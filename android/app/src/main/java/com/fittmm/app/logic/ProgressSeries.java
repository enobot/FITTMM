package com.fittmm.app.logic;

import com.fittmm.app.data.SessionEntry;
import com.fittmm.app.data.WorkoutSession;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The homepage's "My progress" chart: volume per day for the three exercises
 * with the most volume in the range, the same as the website.
 */
public final class ProgressSeries {
    public static final int MAX_LINES = 3;

    private ProgressSeries() {}

    public static class Line {
        public final String name;
        /** Volume in pounds for each day of the range, oldest first. */
        public final double[] values;
        final double total;

        Line(String name, double[] values, double total) {
            this.name = name;
            this.values = values;
            this.total = total;
        }
    }

    public static class Chart {
        /** Every day in the range (yyyy-MM-dd), oldest first, so empty days show as zero. */
        public final List<String> days;
        public final List<Line> lines;

        Chart(List<String> days, List<Line> lines) {
            this.days = days;
            this.lines = lines;
        }

        public boolean hasData() {
            return !lines.isEmpty();
        }
    }

    public static Chart build(List<WorkoutSession> sessions, int dayCount, Calendar today, TimeZone zone) {
        List<String> days = new ArrayList<>();
        Map<String, Integer> dayIndex = new HashMap<>();
        Calendar date = (Calendar) today.clone();
        date.add(Calendar.DAY_OF_MONTH, -(dayCount - 1));
        for (int i = 0; i < dayCount; i++) {
            String key = DaySession.isoDay(date);
            days.add(key);
            dayIndex.put(key, i);
            date.add(Calendar.DAY_OF_MONTH, 1);
        }

        // Volume per exercise per day; the first spelling of a name is the one shown
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, double[]> perDay = new HashMap<>();
        Map<String, Double> totals = new HashMap<>();
        for (WorkoutSession session : sessions) {
            Integer index = dayIndex.get(DaySession.dayOf(session, zone));
            if (index == null) {
                continue;
            }
            for (SessionEntry entry : session.entries) {
                double volume = entry.sets * entry.reps * entry.weightLbs;
                String name = entry.name == null ? "" : entry.name.trim();
                if (volume <= 0 || name.isEmpty()) {
                    continue;
                }
                String key = name.toLowerCase(Locale.US);
                if (!names.containsKey(key)) {
                    names.put(key, name);
                    perDay.put(key, new double[dayCount]);
                    totals.put(key, 0.0);
                }
                perDay.get(key)[index] += volume;
                totals.put(key, totals.get(key) + volume);
            }
        }

        List<Line> all = new ArrayList<>();
        for (Map.Entry<String, String> name : names.entrySet()) {
            all.add(new Line(name.getValue(), perDay.get(name.getKey()), totals.get(name.getKey())));
        }
        // Biggest first; a stable sort keeps ties in the order they were first logged
        all.sort((a, b) -> Double.compare(b.total, a.total));
        return new Chart(days, new ArrayList<>(all.subList(0, Math.min(MAX_LINES, all.size()))));
    }
}
