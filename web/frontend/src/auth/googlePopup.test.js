import { authErrorMessage, signInWithProvider } from "./authService";

// I do not want a real Firebase here, so I give the sign-in code a fake one
// where the popup always gets blocked. I count redirect calls myself with a
// plain number, because Create React App resets jest.fn() mocks before each test.
const mockFirebase = {
    redirectCalls: 0,
    browserLocalPersistence: "local",
    browserSessionPersistence: "session",
    setPersistence: () => Promise.resolve(),
    GoogleAuthProvider: function () {
        this.setCustomParameters = () => {};
    },
    signInWithPopup: () => Promise.reject({ code: "auth/popup-blocked" }),
    signInWithRedirect: () => {
        mockFirebase.redirectCalls += 1;
        return Promise.resolve();
    },
    getAdditionalUserInfo: () => null,
};

jest.mock("./firebase", () => ({
    getFirebase: () => Promise.resolve({ auth: {}, fb: mockFirebase }),
}));

test("TC-F14: a blocked Google popup shows a message instead of a redirect that gets lost", async () => {
    let caught = null;
    try {
        await signInWithProvider("google");
    } catch (err) {
        caught = err;
    }
    expect(caught).not.toBeNull();
    expect(mockFirebase.redirectCalls).toBe(0);
    expect(authErrorMessage(caught)).toBe(
        "Your browser blocked the sign-in window. Allow pop-ups for this site and try again."
    );
});
