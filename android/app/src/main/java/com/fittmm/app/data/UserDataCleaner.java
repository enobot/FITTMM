package com.fittmm.app.data;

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

    /** Deletes the account's file from the phone, then signs out. */
    public void deleteAccount(FittmmRepository.Done callback) {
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
