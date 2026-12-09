package com.fittmm.app.data;

/**
 * Google sign-in, kept on this phone. From the Google account I keep only the
 * email (to tell accounts apart) and the name. There's no password, no
 * FITTMM account server, and nothing about the account leaves the phone.
 */
public final class AuthRepository {
    public static final String GOOGLE = "google.com";

    public boolean isSignedIn() {
        return !PhoneData.currentEmail().isEmpty();
    }

    public String currentEmail() {
        return PhoneData.currentEmail();
    }

    public String displayName() {
        return PhoneData.displayName();
    }

    /**
     * Signs in with the Google account the person picked. The first time an
     * account is used on this phone it gets a fresh, empty profile; isNewUser says so.
     */
    public void signInWithGoogle(String email, String displayName, String firstName, String lastName,
                                 FittmmRepository.ValueCallback<Boolean> isNewUser) {
        if (email == null || email.trim().isEmpty() || !email.contains("@")) {
            isNewUser.onError("Google didn't share an email address. Try another account.");
            return;
        }
        PhoneData.signIn(email, orEmpty(displayName), orEmpty(firstName), orEmpty(lastName), isNewUser);
    }

    public void signOut() {
        PhoneData.signOut();
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text.trim();
    }
}
