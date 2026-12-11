import { act, render, waitFor } from "@testing-library/react";
import { startSync } from "../appearance/sync";
import { AuthProvider, useAuth } from "./AuthContext";

jest.mock("../appearance/sync", () => ({ startSync: jest.fn() }));
jest.mock("./firebase", () => ({ getFirebase: jest.fn() }));

const realFetch = global.fetch;
const stop = jest.fn();
let auth;

const fbUser = {
    uid: "abc",
    email: "a@example.com",
    emailVerified: true,
    providerData: [{ providerId: "password" }],
    metadata: {},
    reload: () => Promise.resolve(),
    getIdToken: () => Promise.resolve("token"),
    getIdTokenResult: () => Promise.resolve({ token: "token", claims: { email_verified: true } }),
};

beforeEach(() => {
    localStorage.clear();
    startSync.mockReturnValue(stop);
    const firebaseAuth = { currentUser: fbUser };
    require("./firebase").getFirebase.mockResolvedValue({
        auth: firebaseAuth,
        fb: {
            onIdTokenChanged: (_, listener) => {
                listener(fbUser);
                return () => {};
            },
        },
    });
    global.fetch = () => Promise.resolve({ ok: true, json: () => Promise.resolve({ id: 7 }) });
});

afterEach(() => {
    global.fetch = realFetch;
});

function Probe() {
    auth = useAuth();
    return null;
}

// Re-reading the user makes a new user object for the same account
test("refreshing the signed-in user does not restart sync", async () => {
    render(<AuthProvider><Probe /></AuthProvider>);
    await waitFor(() => expect(startSync).toHaveBeenCalledTimes(1));

    const before = auth.user;
    await act(() => auth.refresh());

    expect(auth.user).not.toBe(before);
    expect(startSync).toHaveBeenCalledWith(7, "abc");
    expect(startSync).toHaveBeenCalledTimes(1);
    expect(stop).not.toHaveBeenCalled();
});
