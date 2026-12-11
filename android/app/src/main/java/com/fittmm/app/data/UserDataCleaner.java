package com.fittmm.app.data;

import com.fittmm.app.logic.AuthRules;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;

/** Clears training data, or deletes the account from this phone entirely. */
public final class UserDataCleaner {
    private final ApiClient api;

    public UserDataCleaner(ApiClient api) {
        this.api = api;
    }

    /** Removes the plan, logged workouts, custom exercises and weight history. Name and email stay. */
    public void wipeUserData(FittmmRepository.Done callback) {
        api.send("DELETE", "/auth/me/data", null, ProfileRepository.done(callback));
    }

    /**
     * Deletes the Firebase sign-in first, then the account's file on the phone, then signs out.
     * If Firebase refuses (for example the login is too old), nothing on the phone is touched.
     */
    public void deleteAccount(FittmmRepository.Done callback) {
        FirebaseUser user = null;
        try {
            user = FirebaseAuth.getInstance().getCurrentUser();
        } catch (IllegalStateException noFirebase) {
            // Debug builds without google-services.json have no Firebase account
        }
        if (user == null) {
            deleteLocal(callback);
            return;
        }
        user.delete().addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                deleteLocal(callback);
            } else {
                Exception error = task.getException();
                String code = error instanceof FirebaseAuthException
                        ? ((FirebaseAuthException) error).getErrorCode() : null;
                callback.onError(code == null
                        ? "Couldn't delete your sign-in. Check your connection and try again. Nothing was deleted."
                        : AuthRules.messageForCode(code) + " Nothing was deleted.");
            }
        });
    }

    private void deleteLocal(FittmmRepository.Done callback) {
        api.send("DELETE", "/auth/me", null, ProfileRepository.done(new FittmmRepository.Done() {
            @Override
            public void onSuccess() {
                PhoneData.signOut();
                callback.onSuccess();
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        }));
    }
}
