package com.fittmm.app.data;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;

/**
 * Who is signed in on this phone. Firebase Authentication proves the identity (email and
 * password, or Google); from it I keep only the email (to tell accounts apart) and the name.
 * Plan, workouts and weigh-ins never leave the phone.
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
        signInLocal(email, displayName, firstName, lastName, isNewUser);
    }

    /** Opens this phone's account file for an identity Firebase (or the debug fallback) already accepted. */
    public void signInLocal(String email, String displayName, String firstName, String lastName,
                            FittmmRepository.ValueCallback<Boolean> isNewUser) {
        if (email == null || email.trim().isEmpty() || !email.contains("@")) {
            isNewUser.onError("That account has no email address.");
            return;
        }
        PhoneData.signIn(email, orEmpty(displayName), orEmpty(firstName), orEmpty(lastName), isNewUser);
    }

    public void signOut() {
        try {
            FirebaseAuth.getInstance().signOut();
        } catch (IllegalStateException noFirebase) {
            // Debug builds without google-services.json have no Firebase to sign out of
        }
        PhoneData.signOut();
    }

    /** "google.com", "password", or "" when Firebase has nobody signed in. */
    public String providerLabel() {
        try {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null) return "";
            for (UserInfo info : user.getProviderData()) {
                if (GOOGLE.equals(info.getProviderId())) return GOOGLE;
            }
            return "password";
        } catch (IllegalStateException noFirebase) {
            return "";
        }
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text.trim();
    }
}
