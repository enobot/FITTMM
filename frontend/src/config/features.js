// Sign-in options that need extra paid setup in Firebase.
// I'm keeping the code for them, but they stay hidden until I turn them on
// at build time, so nobody clicks a button that can't work yet.
//
// - Apple needs an Apple Developer membership.
// - Texting a recovery code needs Firebase's pay-as-you-go plan.
//
// To turn one on, I build with REACT_APP_ENABLE_APPLE=true or
// REACT_APP_ENABLE_PHONE=true.

function isTurnedOn(value) {
    return String(value || "").trim().toLowerCase() === "true";
}

export const FEATURES = {
    appleSignIn: isTurnedOn(process.env.REACT_APP_ENABLE_APPLE),
    phoneRecovery: isTurnedOn(process.env.REACT_APP_ENABLE_PHONE),
};
