package com.fittmm.app.logic;

import androidx.annotation.Nullable;

import java.util.regex.Pattern;

/** Checks run before Firebase is asked, and plain wording for the errors it returns. */
public final class AuthRules {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s.]+$");
    private static final String BAD_EMAIL = "Enter a valid email address.";

    private AuthRules() {}

    public static boolean isValidEmail(@Nullable String email) {
        return email != null && EMAIL.matcher(email.trim()).matches();
    }

    /** Log in only checks the shape; the password rule applies when it's created, not on every login. */
    @Nullable
    public static String loginProblem(@Nullable String email, @Nullable String password) {
        if (!isValidEmail(email)) return BAD_EMAIL;
        if (password == null || password.isEmpty()) return "Enter your password.";
        return null;
    }

    @Nullable
    public static String signupProblem(@Nullable String email, @Nullable String password) {
        if (!isValidEmail(email)) return BAD_EMAIL;
        return AccountRules.passwordProblem(password);
    }

    @Nullable
    public static String resetProblem(@Nullable String email) {
        if (email == null || email.trim().isEmpty()) return "Enter your email above, then tap Forgot password.";
        return isValidEmail(email) ? null : BAD_EMAIL;
    }

    /** Maps a FirebaseAuthException error code (null for other failures) to a message. */
    public static String messageForCode(@Nullable String code) {
        if (code == null) return "Couldn't sign in. Try again.";
        switch (code) {
            case "ERROR_INVALID_CREDENTIAL":
            case "ERROR_WRONG_PASSWORD":
            case "ERROR_USER_NOT_FOUND":
            case "ERROR_INVALID_EMAIL":
                return "Wrong email or password.";
            case "ERROR_EMAIL_ALREADY_IN_USE":
                return "That email already has an account. Log in instead.";
            case "ERROR_WEAK_PASSWORD":
                return "Use at least 8 characters with a letter and a number.";
            case "ERROR_NETWORK_REQUEST_FAILED":
                return "Can't reach the sign-in service. Check your connection and try again.";
            case "ERROR_TOO_MANY_REQUESTS":
                return "Too many attempts. Wait a few minutes and try again.";
            case "ERROR_OPERATION_NOT_ALLOWED":
                return "Email sign-in isn't turned on for this app yet.";
            case "ERROR_USER_DISABLED":
                return "This account has been disabled.";
            case "ERROR_REQUIRES_RECENT_LOGIN":
                return "For safety, log out and log in again, then retry.";
            default:
                return "Couldn't sign in. Try again.";
        }
    }
}
