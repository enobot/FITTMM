package com.fittmm.app.logic;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * When the app tells the API it was opened: at most once a UTC day, plus once
 * more the first time that day someone is signed in, so the visit can be tied
 * to their account. Same rule as the website's statsApi.js.
 */
public final class VisitRule {
    private VisitRule() {}

    /** The API files visits under the UTC day, so I count days the same way. */
    public static String utcDay(Date when) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(when);
    }

    /** What I save after a visit goes through, e.g. "2026-12-07:in". */
    public static String key(String day, boolean signedIn) {
        return day + ":" + (signedIn ? "in" : "out");
    }

    public static boolean isDue(String lastVisit, String day, boolean signedIn) {
        if (lastVisit == null || lastVisit.isEmpty()) {
            return true;
        }
        int colon = lastVisit.indexOf(':');
        String lastDay = colon < 0 ? lastVisit : lastVisit.substring(0, colon);
        String lastState = colon < 0 ? "" : lastVisit.substring(colon + 1);
        if (!lastDay.equals(day)) {
            return true;
        }
        return signedIn && !lastState.equals("in");
    }
}
