package com.fittmm.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.fittmm.app.logic.VisitRule;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Date;
import java.util.UUID;

/**
 * Tells the FITTMM API the app was opened, so the site owner can see how many
 * people use it. The first launch makes a random ID, kept in this app's own
 * settings; that ID and "android" are all that's sent. No name, email, account
 * or list of screens: accounts live only on the phone now, so the visit is
 * always counted as signed out. Main thread only.
 */
public final class VisitCounter {
    private static final String PREFS = "fittmm_visits";
    private static final String VISITOR = "visitor_id";
    private static final String LAST_VISIT = "last_visit";

    private static ApiClient api;
    private static boolean sending;

    private VisitCounter() {}

    public static void record(Context context) {
        if (sending) {
            return;
        }
        if (api == null) {
            api = new ApiClient();
        }
        SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean signedIn = false;
        String day = VisitRule.utcDay(new Date());
        if (!VisitRule.isDue(prefs.getString(LAST_VISIT, null), day, signedIn)) {
            return;
        }
        String visitor = prefs.getString(VISITOR, null);
        if (visitor == null) {
            visitor = UUID.randomUUID().toString();
            prefs.edit().putString(VISITOR, visitor).apply();
        }
        JSONObject body = new JSONObject();
        try {
            body.put("platform", "android");
            body.put("visitor_id", visitor);
        } catch (JSONException error) {
            return;
        }
        sending = true;
        api.sendAnonymously("POST", "/stats/visit", body, new ApiClient.Callback() {
            @Override
            public void onSuccess(@Nullable Object value) {
                prefs.edit().putString(LAST_VISIT, VisitRule.key(day, signedIn)).apply();
                sending = false;
            }

            @Override
            public void onError(String message, int status) {
                // Counting never gets in the way; I try again the next time a screen opens
                sending = false;
            }
        });
    }
}
