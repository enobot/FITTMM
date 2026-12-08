package com.fittmm.app.logic;

import com.fittmm.app.data.SessionEntry;
import com.fittmm.app.data.Week;
import com.fittmm.app.data.WorkoutSession;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Everything logged on one day, the way the website's "Today's session" card shows it:
 * the planned exercises first (logged or not), then anything else that was logged that day.
 */
public final class DaySession {
    private DaySession() {}

    /** One exercise on the card, with its sets grouped like "2 × 5 at 185 lb". */
    public static class Row {
        public final String name;
        public final List<SessionEntry> groups = new ArrayList<>();

        Row(String name) {
            this.name = name;
        }

        public boolean logged() {
            return !groups.isEmpty();
        }

        public double volume() {
            double total = 0;
            for (SessionEntry group : groups) {
                total += group.sets * group.reps * group.weightLbs;
            }
            return total;
        }

        /** Adds a set group, joining it to the last one when the reps and weight match. */
        void add(SessionEntry group) {
            SessionEntry last = groups.isEmpty() ? null : groups.get(groups.size() - 1);
            if (last != null && last.reps == group.reps && last.weightLbs == group.weightLbs) {
                last.sets += group.sets;
                return;
            }
            SessionEntry copy = new SessionEntry();
            copy.name = name;
            copy.sets = group.sets;
            copy.reps = group.reps;
            copy.weightLbs = group.weightLbs;
            groups.add(copy);
        }
    }

    /** The calendar day a workout happened on, in the user's time zone, or "" if unknown. */
    public static String dayOf(WorkoutSession session, TimeZone zone) {
        if (session.localDate != null && !session.localDate.isEmpty()) {
            return session.localDate;
        }
        if (session.loggedAt <= 0) {
            return "";
        }
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(zone);
        return format.format(new Date(session.loggedAt));
    }

    /** The date of a weekday in the week (Sunday to Saturday) that holds today. */
    public static Calendar dateThisWeek(String dayName, Calendar today) {
        Calendar date = (Calendar) today.clone();
        int todayIndex = today.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;
        date.add(Calendar.DAY_OF_MONTH, Week.indexOf(dayName) - todayIndex);
        return date;
    }

    public static String isoDay(Calendar date) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(date.getTimeZone());
        return format.format(date.getTime());
    }

    public static List<Row> rows(List<String> planned, List<WorkoutSession> sessions, String day, TimeZone zone) {
        // Oldest first, so sets stay in the order they were done
        List<WorkoutSession> thatDay = new ArrayList<>();
        for (WorkoutSession session : sessions) {
            if (day.equals(dayOf(session, zone))) {
                thatDay.add(session);
            }
        }
        Collections.sort(thatDay, (a, b) -> Long.compare(a.loggedAt, b.loggedAt));

        Map<String, Row> logged = new LinkedHashMap<>();
        for (WorkoutSession session : thatDay) {
            for (SessionEntry entry : session.entries) {
                String name = entry.name == null ? "" : entry.name.trim();
                if (name.isEmpty() || entry.reps <= 0 || entry.sets <= 0) {
                    continue;
                }
                String key = name.toLowerCase(Locale.US);
                Row row = logged.get(key);
                if (row == null) {
                    row = new Row(name);
                    logged.put(key, row);
                }
                row.add(entry);
            }
        }

        List<Row> rows = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (String name : planned) {
            String key = name.trim().toLowerCase(Locale.US);
            if (seen.contains(key)) {
                continue;
            }
            seen.add(key);
            Row done = logged.get(key);
            Row row = new Row(name);
            if (done != null) {
                row.groups.addAll(done.groups);
            }
            rows.add(row);
        }
        for (Map.Entry<String, Row> entry : logged.entrySet()) {
            if (!seen.contains(entry.getKey())) {
                rows.add(entry.getValue());
            }
        }
        return rows;
    }

    public static double total(List<Row> rows) {
        double total = 0;
        for (Row row : rows) {
            total += row.volume();
        }
        return total;
    }

    public static boolean anyLogged(List<Row> rows) {
        for (Row row : rows) {
            if (row.logged()) {
                return true;
            }
        }
        return false;
    }
}
