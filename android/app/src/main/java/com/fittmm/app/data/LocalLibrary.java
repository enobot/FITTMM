package com.fittmm.app.data;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The 876-exercise library that ships inside the app (assets/exercise_library.json).
 *
 * It comes from free-exercise-db (github.com/yuhonas/free-exercise-db), which is
 * public domain under the Unlicense. Only the photos are online: they load from
 * the same pinned copy of that repository the website uses.
 */
public final class LocalLibrary {
    public static final String IMAGE_BASE_URL =
            "https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@f00c92c7dcf1216a928a52c3706c7ce8e2f71ed5/exercises/";

    private final List<JSONObject> entries = new ArrayList<>();
    private final Map<String, Integer> indexByLowerName = new HashMap<>();

    public LocalLibrary(String libraryJson) throws JSONException {
        JSONArray exercises = new JSONObject(libraryJson).getJSONArray("exercises");
        for (int i = 0; i < exercises.length(); i++) {
            JSONObject entry = exercises.getJSONObject(i);
            String key = entry.optString("name", "").trim().toLowerCase(Locale.US);
            if (key.isEmpty() || indexByLowerName.containsKey(key)) {
                continue;
            }
            indexByLowerName.put(key, entries.size());
            entries.add(entry);
        }
    }

    public int size() {
        return entries.size();
    }

    /** Library IDs are 1 to size(), in file order. Custom exercises start much higher. */
    @Nullable
    public JSONObject byId(long id) {
        if (id < 1 || id > entries.size()) {
            return null;
        }
        return entries.get((int) id - 1);
    }

    public long idOf(JSONObject entry) {
        Integer index = indexByLowerName.get(entry.optString("name", "").trim().toLowerCase(Locale.US));
        return index == null ? 0 : index + 1;
    }

    @Nullable
    public JSONObject byName(@Nullable String name) {
        if (name == null) {
            return null;
        }
        Integer index = indexByLowerName.get(name.trim().toLowerCase(Locale.US));
        return index == null ? null : entries.get(index);
    }

    public List<JSONObject> all() {
        return entries;
    }

    /** A photo's full address. Full URLs and site paths pass through unchanged, like on the server. */
    public static String imageUrl(@Nullable String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("//")
                || path.startsWith("/")) {
            return path;
        }
        return IMAGE_BASE_URL + path;
    }
}
