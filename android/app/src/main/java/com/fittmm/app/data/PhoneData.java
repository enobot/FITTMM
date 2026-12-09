package com.fittmm.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Where each person's FITTMM data lives: one JSON file per Google account in
 * this app's private storage (files/accounts/). Other apps can't read it, the
 * manifest turns off Android's cloud backup, and nothing is sent to a server.
 * Uninstalling the app deletes it.
 *
 * Every read and write runs on one background thread, one after another, so
 * two saves can never get mixed up. Callbacks come back on the main thread.
 */
public final class PhoneData {
    private static final String PREFS = "fittmm_account";
    private static final String EMAIL = "email";
    private static final String NAME = "display_name";
    private static final String LIBRARY_ASSET = "exercise_library.json";
    private static final long DAY_MS = 86_400_000L;

    private static final ExecutorService DATA = Executors.newSingleThreadExecutor();

    // Set once in FittmmApp.onCreate. Everything below it is only touched on the DATA thread.
    private static Context app;
    private static LocalServer server;
    private static String loadedEmail;
    private static JSONObject loaded;

    private PhoneData() {}

    private static final class Main {
        static final Handler HANDLER = new Handler(Looper.getMainLooper());
    }

    public static void init(Context context) {
        app = context.getApplicationContext();
    }

    private static SharedPreferences prefs() {
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The signed-in Google account's email, or "" when nobody is signed in. */
    public static String currentEmail() {
        return app == null ? "" : prefs().getString(EMAIL, "");
    }

    public static String displayName() {
        return app == null ? "" : prefs().getString(NAME, "");
    }

    /** Signs in on this phone, making the account's file the first time. isNew says which it was. */
    static void signIn(String email, String displayName, String firstName, String lastName,
                       FittmmRepository.ValueCallback<Boolean> callback) {
        String key = email.trim().toLowerCase(Locale.US);
        DATA.execute(() -> {
            boolean isNew;
            try {
                isNew = !accountFile(key).exists();
                if (isNew) {
                    save(key, LocalServer.newAccount(key, firstName, lastName));
                }
            } catch (IOException | JSONException error) {
                Main.HANDLER.post(() -> callback.onError("Couldn't set up your account on this phone."));
                return;
            }
            boolean created = isNew;
            Main.HANDLER.post(() -> {
                prefs().edit().putString(EMAIL, key).putString(NAME, displayName).apply();
                callback.onSuccess(created);
            });
        });
    }

    /** Signing out keeps the data on the phone for next time; it just forgets who is signed in. */
    static void signOut() {
        prefs().edit().remove(EMAIL).remove(NAME).apply();
        DATA.execute(() -> {
            loadedEmail = null;
            loaded = null;
        });
    }

    /** ApiClient's requests end up here and are answered by LocalServer. */
    static void request(String method, String path, @Nullable JSONObject body, ApiClient.Callback callback) {
        String email = currentEmail();
        if (email.isEmpty()) {
            callback.onError("You are not signed in.", 401);
            return;
        }
        // I copy the body now, so later changes to the screen's object can't leak into the saved data
        String bodyText = body == null ? null : body.toString();
        DATA.execute(() -> {
            LocalServer.Response response;
            try {
                response = handle(email, method, path, bodyText);
            } catch (IOException | JSONException | RuntimeException error) {
                Main.HANDLER.post(() -> callback.onError("Couldn't read or save your data on this phone. Try again.", 500));
                return;
            }
            if (response.ok()) {
                Main.HANDLER.post(() -> callback.onSuccess(response.body));
            } else {
                String message = ApiClient.errorMessage(response.body, response.status);
                Main.HANDLER.post(() -> callback.onError(message, response.status));
            }
        });
    }

    private static LocalServer.Response handle(String email, String method, String path, @Nullable String bodyText)
            throws IOException, JSONException {
        if ("DELETE".equals(method) && "/auth/me".equals(path)) {
            File file = accountFile(email);
            new AtomicFile(file).delete();   // the file and any half-written or backup copy
            if (file.exists()) {
                throw new IOException("Couldn't delete " + file);
            }
            loadedEmail = null;
            loaded = null;
            return new LocalServer.Response(200, new JSONObject().put("ok", true));
        }
        JSONObject account = load(email);
        if (account == null) {
            return new LocalServer.Response(401, new JSONObject()
                    .put("detail", "Your account isn't on this phone anymore. Sign in again."));
        }
        JSONObject body = bodyText == null ? null : new JSONObject(bodyText);
        LocalServer.Response response = server().handle(method, path, body, account,
                System.currentTimeMillis(), localToday());
        if (!"GET".equals(method) && response.ok()) {
            save(email, account);
        }
        return response;
    }

    @Nullable
    private static JSONObject load(String email) throws IOException, JSONException {
        if (email.equals(loadedEmail) && loaded != null) {
            return loaded;
        }
        File file = accountFile(email);
        AtomicFile atomic = new AtomicFile(file);
        if (!file.exists() && !new File(file.getPath() + ".bak").exists()) {
            return null;
        }
        JSONObject account = new JSONObject(new String(atomic.readFully(), StandardCharsets.UTF_8));
        loadedEmail = email;
        loaded = account;
        return account;
    }

    /** AtomicFile writes a new copy and swaps it in, so a crash mid-save can't leave half a file. */
    private static void save(String email, JSONObject account) throws IOException {
        AtomicFile atomic = new AtomicFile(accountFile(email));
        FileOutputStream out = null;
        try {
            out = atomic.startWrite();
            out.write(account.toString().getBytes(StandardCharsets.UTF_8));
            atomic.finishWrite(out);
        } catch (IOException error) {
            if (out != null) {
                atomic.failWrite(out);
            }
            // My in-memory copy now has changes the file doesn't; reread the file next time
            loadedEmail = null;
            loaded = null;
            throw error;
        }
        loadedEmail = email;
        loaded = account;
    }

    /** The file name is a hash of the email, so the address itself isn't written in a file name. */
    private static File accountFile(String email) throws IOException {
        File folder = new File(app.getFilesDir(), "accounts");
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Couldn't make " + folder);
        }
        return new File(folder, sha256(email) + ".json");
    }

    private static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format(Locale.US, "%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The exercise library is read from the app's assets the first time it's needed. */
    private static LocalServer server() throws IOException, JSONException {
        if (server == null) {
            try (InputStream in = app.getAssets().open(LIBRARY_ASSET);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                server = new LocalServer(new LocalLibrary(out.toString("UTF-8")));
            }
        }
        return server;
    }

    /** The phone's calendar day, as days since 1970-01-01. */
    private static long localToday() {
        long now = System.currentTimeMillis();
        return Math.floorDiv(now + TimeZone.getDefault().getOffset(now), DAY_MS);
    }
}
