package com.fittmm.app.data;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The FITTMM API's rules, run on the phone against one person's data.
 *
 * Accounts are phone-only now, so nothing goes to a server. I kept the
 * screens and repositories exactly as they were: they still "call" paths like
 * GET /profile, and this class answers with the same JSON (and the same error
 * messages) the FastAPI backend gives. Each rule below is a port of the
 * matching route in backend/routers.
 *
 * This class is plain Java with no Android parts, so the unit tests run it
 * directly. It changes the account document in place; saving it is PhoneData's job.
 */
public final class LocalServer {
    /** Custom exercises get IDs from here up, far past the library's 1 to 876. */
    public static final long FIRST_CUSTOM_ID = 1_000_000L;
    private static final int SESSION_LIMIT = 500;
    private static final long DAY_MS = 86_400_000L;

    // Everyday names the quick picks use, mapped to their library entries (same as the server)
    private static final Map<String, String> EVERYDAY_NAMES = new HashMap<>();

    static {
        EVERYDAY_NAMES.put("squats", "Barbell Squat");
        EVERYDAY_NAMES.put("deadlifts", "Barbell Deadlift");
        EVERYDAY_NAMES.put("hip thrusts", "Barbell Hip Thrust");
        EVERYDAY_NAMES.put("front squat", "Front Barbell Squat");
        EVERYDAY_NAMES.put("glute bridges", "Barbell Glute Bridge");
        EVERYDAY_NAMES.put("split squats", "Split Squat with Dumbbells");
        EVERYDAY_NAMES.put("bulgarians", "Split Squat with Dumbbells");
    }

    /** What a route sends back: a status and a JSONObject, a JSONArray, or null. */
    public static final class Response {
        public final int status;
        @Nullable
        public final Object body;

        Response(int status, @Nullable Object body) {
            this.status = status;
            this.body = body;
        }

        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    /** A request the rules turn down. It becomes {"detail": message}, like FastAPI's errors. */
    private static final class Problem extends Exception {
        final int status;

        Problem(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private final LocalLibrary library;

    public LocalServer(LocalLibrary library) {
        this.library = library;
    }

    /** A brand-new account: just the name from Google and the email. */
    public static JSONObject newAccount(String email, String fname, String lname) throws JSONException {
        JSONObject profile = new JSONObject()
                .put("fname", clip(fname, 50))
                .put("lname", clip(lname, 50))
                .put("unit_system", "imperial");
        return new JSONObject()
                .put("version", 1)
                .put("email", email)
                .put("profile", profile)
                .put("weights", new JSONArray())
                .put("custom_exercises", new JSONArray())
                .put("sessions", new JSONArray())
                .put("next_weight_id", 1)
                .put("next_session_id", 1)
                .put("next_exercise_id", FIRST_CUSTOM_ID);
    }

    /**
     * Answers one request.
     *
     * @param target    a path with an optional query, e.g. /workout/volume?days=30
     * @param nowMillis the current time, for when a workout was logged
     * @param today     the phone's calendar day, as days since 1970-01-01
     */
    public Response handle(String method, String target, @Nullable JSONObject body, JSONObject account,
                           long nowMillis, long today) throws JSONException {
        String path = target;
        Map<String, String> query = new HashMap<>();
        int mark = target.indexOf('?');
        if (mark >= 0) {
            path = target.substring(0, mark);
            query = parseQuery(target.substring(mark + 1));
        }
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        JSONObject in = body == null ? new JSONObject() : body;
        try {
            return new Response(200, route(method, path, query, in, account, nowMillis, today));
        } catch (Problem problem) {
            return new Response(problem.status, new JSONObject().put("detail", problem.getMessage()));
        }
    }

    private Object route(String method, String path, Map<String, String> query, JSONObject in,
                         JSONObject account, long nowMillis, long today) throws Problem, JSONException {
        switch (method + " " + path) {
            case "GET /profile":
                return profileOut(account, today);
            case "PATCH /profile":
                return updateProfile(account, in, today);
            case "GET /profile/weights":
                return weightsOut(account);
            case "POST /profile/weights":
                return addWeight(account, in, today);
            case "GET /workout/plan":
                return planOut(account);
            case "PUT /workout/plan":
                return replacePlan(account, in);
            case "GET /workout/exercises":
                return listExercises(account, query);
            case "POST /workout/exercises":
                return createExercise(account, in);
            case "GET /workout/videos":
                return searchVideos(query.get("q"));
            case "POST /workout/sessions":
                return addSession(account, in, nowMillis);
            case "GET /workout/sessions":
                return listSessions(account);
            case "GET /workout/volume":
                return volume(account, query, nowMillis);
            case "DELETE /auth/me/data":
                return wipeTrainingData(account);
            default:
                break;
        }
        String weights = "/profile/weights/";
        if ("DELETE".equals(method) && path.startsWith(weights)) {
            return deleteWeight(account, pathId(path.substring(weights.length()), "Weight entry not found"));
        }
        String exercises = "/workout/exercises/";
        if ("GET".equals(method) && path.startsWith(exercises)) {
            String rest = path.substring(exercises.length());
            if (rest.endsWith("/videos")) {
                long id = pathId(rest.substring(0, rest.length() - "/videos".length()), "Exercise not found");
                return videoSearch(tutorialQuery(findExercise(account, id).optString("name", "")));
            }
            return exerciseDetail(account, pathId(rest, "Exercise not found"));
        }
        throw new Problem(404, "Not Found");
    }

    // ---------- Profile (backend/routers/profile.py) ----------

    private JSONObject profileOut(JSONObject account, long today) throws JSONException {
        JSONObject p = account.getJSONObject("profile");
        List<JSONObject> entries = weightsNewestFirst(account);
        Double previous = entries.size() > 1 ? entries.get(1).getDouble("weight") : null;
        Double weight = optNumber(p, "weight");
        Double height = optNumber(p, "height");
        Double bmi = bmiFor(weight, height);
        String birthday = optText(p, "date_of_birth");
        Integer age = ageOn(birthday, today);
        String fname = optText(p, "fname");
        boolean complete = fname != null && !fname.isEmpty() && age != null
                && height != null && height != 0 && weight != null && weight != 0;
        return new JSONObject()
                .put("id", 1)
                .put("email", account.optString("email", ""))
                .put("fname", fname == null ? "" : fname)
                .put("lname", orEmpty(optText(p, "lname")))
                .put("date_of_birth", age != null ? birthday : JSONObject.NULL)
                .put("age", orNull(age))
                .put("gender", orNull(optText(p, "gender")))
                .put("height", orNull(height))
                .put("weight", orNull(weight))
                .put("previous_weight", orNull(previous))
                .put("goal_weight", orNull(optNumber(p, "goal_weight")))
                .put("unit_system", p.optString("unit_system", "imperial"))
                .put("bmi", orNull(bmi))
                .put("bmi_category", orNull(bmiCategory(bmi)))
                .put("profile_complete", complete);
    }

    @Nullable
    static Integer ageOn(@Nullable String birthday, long today) {
        Long day = LocalVolume.dayNumber(birthday);
        if (day == null) {
            return null;
        }
        int[] born = parts(LocalVolume.isoDay(day));
        if (born[0] <= 1900) {
            return null;
        }
        int[] now = parts(LocalVolume.isoDay(today));
        boolean beforeBirthday = now[1] < born[1] || (now[1] == born[1] && now[2] < born[2]);
        return now[0] - born[0] - (beforeBirthday ? 1 : 0);
    }

    @Nullable
    static Double bmiFor(@Nullable Double weightLb, @Nullable Double heightIn) {
        if (weightLb == null || heightIn == null || weightLb == 0 || heightIn == 0) {
            return null;
        }
        return round1(703 * weightLb / (heightIn * heightIn));
    }

    @Nullable
    static String bmiCategory(@Nullable Double bmi) {
        if (bmi == null) {
            return null;
        }
        if (bmi < 18.5) {
            return "Underweight";
        }
        if (bmi < 25) {
            return "Healthy weight";
        }
        if (bmi < 30) {
            return "Overweight";
        }
        return "Obesity";
    }

    private JSONObject updateProfile(JSONObject account, JSONObject in, long today) throws Problem, JSONException {
        // Check everything first, like the server's schema does, so a bad field changes nothing
        Map<String, Object> changes = new HashMap<>();
        for (String[] field : new String[][]{{"fname", "First name"}, {"lname", "Last name"}, {"gender", "Gender"}}) {
            if (in.has(field[0])) {
                changes.put(field[0], text(in, field[0], field[1], 50));
            }
        }
        if (in.has("date_of_birth")) {
            changes.put("date_of_birth", birthday(in, today));
        }
        if (in.has("height")) {
            changes.put("height", orNull(number(in, "height", "Height must be between 20 and 108 inches.", 20, 108)));
        }
        Double newWeight = number(in, "weight", "Weight must be between 20 and 1000 lb.", 20, 1000);
        if (in.has("goal_weight")) {
            changes.put("goal_weight", orNull(number(in, "goal_weight",
                    "Goal weight must be between 20 and 1000 lb.", 20, 1000)));
        }
        if (in.has("unit_system") && !in.isNull("unit_system")) {
            Object units = in.opt("unit_system");
            if (!"imperial".equals(units) && !"metric".equals(units)) {
                throw new Problem(422, "Units must be imperial or metric.");
            }
            changes.put("unit_system", units);
        }
        String weighInDay = weighInDay(in, today);

        JSONObject p = account.getJSONObject("profile");
        for (Map.Entry<String, Object> change : changes.entrySet()) {
            if (change.getValue() == JSONObject.NULL) {
                p.remove(change.getKey());
            } else {
                p.put(change.getKey(), change.getValue());
            }
        }
        // A new weight from the profile form is that day's weigh-in
        Double current = optNumber(p, "weight");
        if (newWeight != null && !newWeight.equals(current)) {
            JSONObject sameDay = null;
            for (JSONObject entry : list(account.getJSONArray("weights"))) {
                if (weighInDay.equals(entry.optString("recorded_on"))) {
                    sameDay = entry;
                    break;
                }
            }
            if (sameDay != null) {
                sameDay.put("weight", newWeight);
            } else {
                account.getJSONArray("weights").put(newWeightEntry(account, newWeight, weighInDay));
            }
            syncCurrentWeight(account);
        }
        return profileOut(account, today);
    }

    private JSONArray weightsOut(JSONObject account) throws JSONException {
        JSONArray out = new JSONArray();
        for (JSONObject entry : weightsNewestFirst(account)) {
            out.put(copy(entry));
        }
        return out;
    }

    private JSONObject addWeight(JSONObject account, JSONObject in, long today) throws Problem, JSONException {
        Double weight = number(in, "weight", "Weight must be between 20 and 1000 lb.", 20, 1000);
        if (weight == null) {
            throw new Problem(422, "Weight must be between 20 and 1000 lb.");
        }
        JSONObject entry = newWeightEntry(account, weight, weighInDay(in, today));
        account.getJSONArray("weights").put(entry);
        syncCurrentWeight(account);
        return copy(entry);
    }

    private JSONObject deleteWeight(JSONObject account, long id) throws Problem, JSONException {
        JSONArray weights = account.getJSONArray("weights");
        int found = -1;
        for (int i = 0; i < weights.length(); i++) {
            if (weights.getJSONObject(i).optLong("id") == id) {
                found = i;
                break;
            }
        }
        if (found < 0) {
            throw new Problem(404, "Weight entry not found");
        }
        weights.remove(found);
        List<JSONObject> remaining = weightsNewestFirst(account);
        JSONObject p = account.getJSONObject("profile");
        if (remaining.isEmpty()) {
            p.remove("weight");
        } else {
            p.put("weight", remaining.get(0).getDouble("weight"));
        }
        return new JSONObject().put("ok", true);
    }

    private static JSONObject newWeightEntry(JSONObject account, double weight, String day) throws JSONException {
        long id = account.optLong("next_weight_id", 1);
        account.put("next_weight_id", id + 1);
        return new JSONObject().put("id", id).put("weight", weight).put("recorded_on", day);
    }

    /** The profile's weight always mirrors the newest weigh-in. */
    private static void syncCurrentWeight(JSONObject account) throws JSONException {
        List<JSONObject> entries = weightsNewestFirst(account);
        if (!entries.isEmpty()) {
            account.getJSONObject("profile").put("weight", entries.get(0).getDouble("weight"));
        }
    }

    private static List<JSONObject> weightsNewestFirst(JSONObject account) throws JSONException {
        List<JSONObject> entries = list(account.getJSONArray("weights"));
        Collections.sort(entries, (a, b) -> {
            int byDay = b.optString("recorded_on").compareTo(a.optString("recorded_on"));
            return byDay != 0 ? byDay : Long.compare(b.optLong("id"), a.optLong("id"));
        });
        return entries;
    }

    // ---------- Plan (backend/routers/workout.py) ----------

    private JSONObject planOut(JSONObject account) throws Problem, JSONException {
        JSONObject plan = account.optJSONObject("plan");
        if (plan == null) {
            throw new Problem(404, "Plan not found");
        }
        JSONArray workouts = new JSONArray();
        JSONArray stored = plan.getJSONArray("workouts");
        long rowId = 1;
        for (int w = 0; w < stored.length(); w++) {
            JSONObject workout = stored.getJSONObject(w);
            JSONArray rows = new JSONArray();
            for (JSONObject row : list(workout.getJSONArray("rows"))) {
                JSONObject out = new JSONObject()
                        .put("id", rowId++)
                        .put("workoutid", w + 1)
                        .put("exerciseid", row.getLong("exerciseid"))
                        .put("weight", JSONObject.NULL)
                        .put("duration", JSONObject.NULL)
                        .put("day_of_week", row.getInt("day_of_week"))
                        .put("name", row.getString("name"));
                for (String field : TARGET_FIELDS) {
                    out.put(field, row.isNull(field) ? JSONObject.NULL : row.get(field));
                }
                rows.put(out);
            }
            workouts.put(new JSONObject()
                    .put("id", w + 1)
                    .put("name", workout.optString("name", ""))
                    .put("description", workout.optString("description", ""))
                    .put("workout_exercises", rows));
        }
        return new JSONObject()
                .put("id", 1)
                .put("name", plan.optString("name", ""))
                .put("description", plan.optString("description", ""))
                .put("workouts", workouts);
    }

    private JSONObject replacePlan(JSONObject account, JSONObject in) throws Problem, JSONException {
        if (!(in.opt("name") instanceof String) || !(in.opt("description") instanceof String)
                || in.optJSONArray("workouts") == null) {
            throw new Problem(422, "A plan needs a name, a description and its workouts.");
        }
        // Everything is checked before the old plan goes, so a bad row leaves it untouched
        JSONArray workouts = new JSONArray();
        for (JSONObject workout : list(in.getJSONArray("workouts"))) {
            JSONArray rows = new JSONArray();
            JSONArray incoming = workout.optJSONArray("workout_exercises");
            for (int i = 0; incoming != null && i < incoming.length(); i++) {
                JSONObject row = incoming.getJSONObject(i);
                long exerciseId = row.optLong("exerciseid", -1);
                JSONObject exercise = exerciseById(account, exerciseId);
                if (exercise == null) {
                    throw new Problem(404, "Exercise " + exerciseId + " not found");
                }
                int day = row.optInt("day_of_week", -1);
                if (day < 0 || day > 6) {
                    throw new Problem(400, row.opt("day_of_week") + " is not a valid day of the week");
                }
                // I keep the name too, so the plan still reads right if the library's order ever changes
                JSONObject stored = new JSONObject()
                        .put("exerciseid", exerciseId)
                        .put("name", exercise.getString("name"))
                        .put("day_of_week", day);
                copyTargets(row, stored);
                rows.put(stored);
            }
            workouts.put(new JSONObject()
                    .put("name", workout.optString("name", ""))
                    .put("description", workout.optString("description", ""))
                    .put("rows", rows));
        }
        account.put("plan", new JSONObject()
                .put("name", in.getString("name"))
                .put("description", in.getString("description"))
                .put("workouts", workouts));
        return planOut(account);
    }

    private static final String[] TARGET_FIELDS = {"sets", "reps", "reps_max", "rest_seconds", "progression"};

    /** The same limits as the server's schema; a missing or null field is left out. */
    private static void copyTargets(JSONObject from, JSONObject to) throws Problem, JSONException {
        copyWhole(from, to, "sets", 1, 20);
        copyWhole(from, to, "reps", 1, 100);
        copyWhole(from, to, "reps_max", 1, 100);
        copyWhole(from, to, "rest_seconds", 0, 600);
        if (!from.isNull("progression")) {
            Object text = from.get("progression");
            if (!(text instanceof String) || ((String) text).length() > 250) {
                throw new Problem(422, "The progression note can be up to 250 characters.");
            }
            to.put("progression", text);
        }
    }

    private static void copyWhole(JSONObject from, JSONObject to, String key, int min, int max)
            throws Problem, JSONException {
        if (from.isNull(key)) {
            return;
        }
        double value = from.optDouble(key, Double.NaN);
        if (value != Math.rint(value) || value < min || value > max) {
            throw new Problem(422, key.replace('_', ' ') + " must be a whole number from " + min + " to " + max + ".");
        }
        to.put(key, (int) value);
    }

    // ---------- Exercises ----------

    private JSONArray listExercises(JSONObject account, Map<String, String> query) throws JSONException {
        List<JSONObject> all = new ArrayList<>();
        for (JSONObject entry : library.all()) {
            all.add(libraryOut(entry));
        }
        for (JSONObject custom : list(account.getJSONArray("custom_exercises"))) {
            all.add(customOut(custom));
        }
        // The same optional filters as the server; the app itself asks for everything
        String q = lower(query.get("q"));
        List<JSONObject> kept = new ArrayList<>();
        for (JSONObject exercise : all) {
            if (!q.isEmpty() && !exercise.optString("name").toLowerCase(Locale.US).contains(q)) {
                continue;
            }
            if (!matches(exercise, "body_part", query) || !matches(exercise, "equipment", query)
                    || !matches(exercise, "level", query) || !matches(exercise, "category", query)) {
                continue;
            }
            kept.add(exercise);
        }
        Collections.sort(kept, (a, b) -> a.optString("name").toLowerCase(Locale.US)
                .compareTo(b.optString("name").toLowerCase(Locale.US)));
        JSONArray out = new JSONArray();
        for (JSONObject exercise : kept) {
            out.put(exercise);
        }
        return out;
    }

    private static boolean matches(JSONObject exercise, String key, Map<String, String> query) {
        String wanted = lower(query.get(key));
        return wanted.isEmpty() || (!exercise.isNull(key) && wanted.equals(exercise.optString(key)));
    }

    private JSONObject createExercise(JSONObject account, JSONObject in) throws Problem, JSONException {
        if (!(in.opt("name") instanceof String)) {
            throw new Problem(422, "Exercise name must be 1 to 100 characters");
        }
        String asTyped = in.getString("name");
        String name = asTyped.trim();
        if (name.isEmpty() || name.length() > 100) {
            throw new Problem(400, "Exercise name must be 1 to 100 characters");
        }
        // Only the library and this person's own exercises can clash
        if (findByName(account, name) != null) {
            throw new Problem(400, "Exercise with name '" + asTyped + "' already exists");
        }
        String bodyPart = null;
        if (in.has("body_part") && !in.isNull("body_part")) {
            bodyPart = lower(in.optString("body_part"));
            if (bodyPart.length() > 50) {
                throw new Problem(422, "Body part must be 50 characters or fewer.");
            }
            if (bodyPart.isEmpty()) {
                bodyPart = null;
            }
        }
        long id = account.optLong("next_exercise_id", FIRST_CUSTOM_ID);
        account.put("next_exercise_id", id + 1);
        JSONObject custom = new JSONObject()
                .put("id", id)
                .put("name", name)
                .put("description", in.optString("description", ""))
                .put("image", in.optString("image", ""))
                .put("body_part", orNull(bodyPart));
        account.getJSONArray("custom_exercises").put(custom);
        return customOut(custom);
    }

    private JSONObject exerciseDetail(JSONObject account, long id) throws Problem, JSONException {
        JSONObject found = findExercise(account, id);
        boolean fromLibrary = id < FIRST_CUSTOM_ID;
        JSONObject out = fromLibrary ? libraryOut(found) : customOut(found);
        String name = found.optString("name", "");
        out.put("force", fromLibrary ? found.opt("force") : JSONObject.NULL)
                .put("mechanic", fromLibrary ? found.opt("mechanic") : JSONObject.NULL)
                .put("secondary_muscles", fromLibrary ? copyArray(found.optJSONArray("secondary_muscles")) : new JSONArray())
                .put("instructions", fromLibrary ? copyArray(found.optJSONArray("instructions")) : new JSONArray())
                .put("tips", new JSONArray(FormTips.forExercise(name,
                        fromLibrary ? optText(found, "category") : null,
                        fromLibrary ? optText(found, "equipment") : null)))
                .put("video_query", tutorialQuery(name));
        return out;
    }

    private JSONObject libraryOut(JSONObject entry) throws JSONException {
        JSONArray images = new JSONArray();
        JSONArray paths = entry.optJSONArray("images");
        for (int i = 0; paths != null && i < paths.length(); i++) {
            String path = paths.optString(i, "");
            if (!path.isEmpty()) {
                images.put(LocalLibrary.imageUrl(path));
            }
        }
        return new JSONObject()
                .put("id", library.idOf(entry))
                .put("name", entry.optString("name", ""))
                .put("description", "")
                .put("image", images.length() > 0 ? images.getString(0) : "")
                .put("body_part", orNull(optText(entry, "body_part")))
                .put("userid", JSONObject.NULL)
                .put("slug", orNull(optText(entry, "slug")))
                .put("category", orNull(optText(entry, "category")))
                .put("equipment", orNull(optText(entry, "equipment")))
                .put("level", orNull(optText(entry, "level")))
                .put("primary_muscles", copyArray(entry.optJSONArray("primary_muscles")))
                .put("images", images);
    }

    private static JSONObject customOut(JSONObject custom) throws JSONException {
        String image = custom.optString("image", "");
        JSONArray images = new JSONArray();
        if (!image.isEmpty()) {
            images.put(LocalLibrary.imageUrl(image));
        }
        return new JSONObject()
                .put("id", custom.getLong("id"))
                .put("name", custom.optString("name", ""))
                .put("description", custom.optString("description", ""))
                .put("image", images.length() > 0 ? images.getString(0) : "")
                .put("body_part", orNull(optText(custom, "body_part")))
                .put("userid", 1)
                .put("slug", JSONObject.NULL)
                .put("category", JSONObject.NULL)
                .put("equipment", JSONObject.NULL)
                .put("level", JSONObject.NULL)
                .put("primary_muscles", new JSONArray())
                .put("images", images);
    }

    private JSONObject findExercise(JSONObject account, long id) throws Problem, JSONException {
        JSONObject found = exerciseById(account, id);
        if (found == null) {
            throw new Problem(404, "Exercise not found");
        }
        return found;
    }

    @Nullable
    private JSONObject exerciseById(JSONObject account, long id) throws JSONException {
        if (id < FIRST_CUSTOM_ID) {
            return library.byId(id);
        }
        for (JSONObject custom : list(account.getJSONArray("custom_exercises"))) {
            if (custom.optLong("id") == id) {
                return custom;
            }
        }
        return null;
    }

    /** The library entry first, then this person's own, like find_visible_exercise. */
    @Nullable
    private JSONObject findByName(JSONObject account, String name) throws JSONException {
        JSONObject fromLibrary = library.byName(name);
        if (fromLibrary != null) {
            return fromLibrary;
        }
        String key = name.trim().toLowerCase(Locale.US);
        for (JSONObject custom : list(account.getJSONArray("custom_exercises"))) {
            if (custom.optString("name", "").trim().toLowerCase(Locale.US).equals(key)) {
                return custom;
            }
        }
        return null;
    }

    @Nullable
    String bodyPartOf(JSONObject account, String name) throws JSONException {
        JSONObject exercise = findByName(account, name);
        String part = exercise == null ? null : optText(exercise, "body_part");
        if (part != null && !part.isEmpty()) {
            return part;
        }
        String alias = EVERYDAY_NAMES.get(name.trim().toLowerCase(Locale.US));
        if (alias != null) {
            JSONObject fromAlias = findByName(account, alias);
            return fromAlias == null ? null : optText(fromAlias, "body_part");
        }
        return null;
    }

    // ---------- Tutorial videos ----------
    // The server searched YouTube with its own API key. The phone has no key, so
    // I answer the way the server does when it isn't set up: no videos, plus a
    // link that opens the same search on YouTube.

    static String tutorialQuery(String exerciseName) {
        return "how to do " + exerciseName + " proper form";
    }

    private static JSONObject searchVideos(@Nullable String q) throws Problem, JSONException {
        if (q == null || q.length() < 2 || q.length() > 150) {
            throw new Problem(422, "Search for 2 to 150 characters.");
        }
        return videoSearch(q);
    }

    static JSONObject videoSearch(String q) throws JSONException {
        String query = q.trim().toLowerCase(Locale.US).replaceAll("\\s+", " ");
        if (query.length() > 200) {
            query = query.substring(0, 200);
        }
        return new JSONObject()
                .put("configured", false)
                .put("query", query)
                .put("videos", new JSONArray())
                .put("search_url", "https://www.youtube.com/results?search_query=" + quotePlus(query))
                .put("error", JSONObject.NULL);
    }

    /** Python's quote_plus: spaces become +, and only letters, digits and _.-~ stay as they are. */
    static String quotePlus(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8").replace("*", "%2A").replace("%7E", "~");
        } catch (UnsupportedEncodingException error) {
            throw new IllegalStateException(error);
        }
    }

    // ---------- Workout sessions ----------

    private static JSONObject addSession(JSONObject account, JSONObject in, long nowMillis)
            throws Problem, JSONException {
        JSONObject payload = in.optJSONObject("payload");
        if (payload == null) {
            throw new Problem(422, "A workout needs its details.");
        }
        long id = account.optLong("next_session_id", 1);
        account.put("next_session_id", id + 1);
        JSONObject row = new JSONObject()
                .put("id", id)
                .put("logged_at", isoInstant(nowMillis))
                .put("payload", copy(payload));
        account.getJSONArray("sessions").put(row);
        return copy(row);
    }

    private static JSONArray listSessions(JSONObject account) throws JSONException {
        List<JSONObject> rows = sessionsNewestFirst(account);
        JSONArray out = new JSONArray();
        for (int i = 0; i < rows.size() && i < SESSION_LIMIT; i++) {
            out.put(copy(rows.get(i)));
        }
        return out;
    }

    private static List<JSONObject> sessionsNewestFirst(JSONObject account) throws JSONException {
        List<JSONObject> rows = list(account.getJSONArray("sessions"));
        Collections.sort(rows, (a, b) -> {
            int byTime = Long.compare(ApiJson.parseInstant(b.optString("logged_at")),
                    ApiJson.parseInstant(a.optString("logged_at")));
            return byTime != 0 ? byTime : Long.compare(b.optLong("id"), a.optLong("id"));
        });
        return rows;
    }

    // ---------- Volume ----------

    private JSONObject volume(JSONObject account, Map<String, String> query, long nowMillis)
            throws Problem, JSONException {
        int days = wholeNumber(query.get("days"), 30, 1, 365, "days must be between 1 and 365.");
        int offset = wholeNumber(query.get("tz_offset"), 0, -840, 840, "tz_offset must be between -840 and 840.");
        long today;
        String todayText = query.get("today");
        if (todayText == null || todayText.isEmpty()) {
            today = Math.floorDiv(nowMillis - offset * 60_000L, DAY_MS);
        } else {
            Long parsed = LocalVolume.dayNumber(todayText);
            if (parsed == null || todayText.length() != 10) {
                throw new Problem(422, "today must be a date like 2026-12-07.");
            }
            today = parsed;
        }
        // Same window the server reads: the range, last week, and two days of slack for time zones
        long since = Math.min(today - (days - 1), today - 14) - 2;
        List<LocalVolume.Logged> sessions = new ArrayList<>();
        for (JSONObject row : list(account.getJSONArray("sessions"))) {
            String loggedAt = row.optString("logged_at", "");
            if (ApiJson.parseInstant(loggedAt) >= since * DAY_MS) {
                sessions.add(new LocalVolume.Logged(row.optJSONObject("payload"), loggedAt));
            }
        }
        Map<String, String> parts = new HashMap<>();
        return LocalVolume.compute(sessions, name -> {
            String key = name.toLowerCase(Locale.US);
            if (!parts.containsKey(key)) {
                try {
                    parts.put(key, bodyPartOf(account, name));
                } catch (JSONException error) {
                    parts.put(key, null);
                }
            }
            return parts.get(key);
        }, days, today, offset);
    }

    // ---------- Your data (backend/routers/auth.py) ----------

    /** Plan, workouts, custom exercises and weigh-ins go; the name and email stay. */
    private static JSONObject wipeTrainingData(JSONObject account) throws JSONException {
        account.remove("plan");
        account.put("sessions", new JSONArray());
        account.put("custom_exercises", new JSONArray());
        account.put("weights", new JSONArray());
        JSONObject p = account.getJSONObject("profile");
        for (String field : new String[]{"gender", "weight", "height", "goal_weight", "date_of_birth"}) {
            p.remove(field);
        }
        return new JSONObject().put("ok", true);
    }

    // ---------- Checking input ----------

    private static Object text(JSONObject in, String key, String label, int max) throws Problem {
        if (in.isNull(key)) {
            return JSONObject.NULL;
        }
        Object value = in.opt(key);
        if (!(value instanceof String)) {
            throw new Problem(422, label + " must be text.");
        }
        String trimmed = ((String) value).trim();
        if (trimmed.length() > max) {
            throw new Problem(422, label + " must be " + max + " characters or fewer.");
        }
        return trimmed;
    }

    private static Object birthday(JSONObject in, long today) throws Problem {
        if (in.isNull("date_of_birth")) {
            return JSONObject.NULL;
        }
        String value = in.optString("date_of_birth", "");
        Long day = value.length() == 10 ? LocalVolume.dayNumber(value) : null;
        if (day == null) {
            throw new Problem(422, "Enter a real birthday.");
        }
        if (day > today) {
            throw new Problem(422, "Birthday can't be in the future");
        }
        if (parts(value)[0] < 1900) {
            throw new Problem(422, "Birthday must be after 1900");
        }
        Integer age = ageOn(value, today);
        if (age != null && age < 13) {
            throw new Problem(422, "You must be at least 13 to use FITTMM");
        }
        return value;
    }

    /** The day a weigh-in belongs to: the one sent, or the phone's today. One day ahead is allowed, like the server. */
    private static String weighInDay(JSONObject in, long today) throws Problem {
        if (!in.has("recorded_on") || in.isNull("recorded_on")) {
            return LocalVolume.isoDay(today);
        }
        String value = in.optString("recorded_on", "");
        Long day = value.length() == 10 ? LocalVolume.dayNumber(value) : null;
        if (day == null) {
            throw new Problem(422, "Enter a real date.");
        }
        if (day > today + 1) {
            throw new Problem(422, "Date can't be in the future");
        }
        return value;
    }

    @Nullable
    private static Double number(JSONObject in, String key, String rangeMessage, double min, double max)
            throws Problem {
        if (!in.has(key) || in.isNull(key)) {
            return null;
        }
        Object value = in.opt(key);
        double n;
        if (value instanceof Number) {
            n = ((Number) value).doubleValue();
        } else if (value instanceof String) {
            try {
                n = Double.parseDouble(((String) value).trim());
            } catch (NumberFormatException error) {
                throw new Problem(422, rangeMessage);
            }
        } else {
            throw new Problem(422, rangeMessage);
        }
        if (Double.isNaN(n) || n < min || n > max) {
            throw new Problem(422, rangeMessage);
        }
        return n;
    }

    private static int wholeNumber(@Nullable String text, int fallback, int min, int max, String message)
            throws Problem {
        if (text == null || text.isEmpty()) {
            return fallback;
        }
        try {
            int n = Integer.parseInt(text.trim());
            if (n < min || n > max) {
                throw new Problem(422, message);
            }
            return n;
        } catch (NumberFormatException error) {
            throw new Problem(422, message);
        }
    }

    private static long pathId(String text, String notFound) throws Problem {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException error) {
            throw new Problem(404, notFound);
        }
    }

    // ---------- Small helpers ----------

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> values = new HashMap<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            try {
                values.put(URLDecoder.decode(key, "UTF-8"), URLDecoder.decode(value, "UTF-8"));
            } catch (UnsupportedEncodingException | IllegalArgumentException error) {
                values.put(key, value);
            }
        }
        return values;
    }

    static String isoInstant(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(millis));
    }

    private static int[] parts(String isoDay) {
        return new int[]{
                Integer.parseInt(isoDay.substring(0, 4)),
                Integer.parseInt(isoDay.substring(5, 7)),
                Integer.parseInt(isoDay.substring(8, 10))
        };
    }

    private static List<JSONObject> list(@Nullable JSONArray array) throws JSONException {
        List<JSONObject> items = new ArrayList<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    /** Callers get their own copy, so nothing outside can change the saved data by accident. */
    private static JSONObject copy(JSONObject json) throws JSONException {
        return new JSONObject(json.toString());
    }

    private static JSONArray copyArray(@Nullable JSONArray array) throws JSONException {
        return array == null ? new JSONArray() : new JSONArray(array.toString());
    }

    @Nullable
    private static String optText(JSONObject json, String key) {
        return json.has(key) && !json.isNull(key) ? json.optString(key) : null;
    }

    @Nullable
    private static Double optNumber(JSONObject json, String key) {
        if (!json.has(key) || json.isNull(key)) {
            return null;
        }
        double value = json.optDouble(key);
        return Double.isNaN(value) ? null : value;
    }

    private static Object orNull(@Nullable Object value) {
        return value == null ? JSONObject.NULL : value;
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    private static String lower(@Nullable String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.US);
    }

    private static String clip(@Nullable String value, int max) {
        String text = value == null ? "" : value.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
