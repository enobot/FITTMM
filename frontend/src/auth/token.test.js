import { getProfile } from "../api/accountApi";
import { tokenFor } from "./token";

// A fake Firebase where I control whether it's set up, whether it loads, and
// which token the signed-in user hands back. Plain values instead of jest.fn()
// because Create React App resets jest.fn() mocks before each test.
const mockState = {
    configured: true,
    loadFails: false,
    freshToken: "fresh-token",
};

jest.mock("./firebase", () => ({
    isFirebaseConfigured: () => mockState.configured,
    getFirebase: () => {
        if (mockState.loadFails) return Promise.reject(new Error("offline"));
        return Promise.resolve({
            auth: { currentUser: { uid: "abc", getIdToken: () => Promise.resolve(mockState.freshToken) } },
        });
    },
}));

const realFetch = global.fetch;
let sentHeaders = null;

beforeEach(() => {
    mockState.configured = true;
    mockState.loadFails = false;
    sentHeaders = null;
    localStorage.setItem("token", "expired-token");
    global.fetch = (url, options) => {
        sentHeaders = options.headers;
        return Promise.resolve({
            ok: true,
            status: 200,
            text: () => Promise.resolve('{"profile_complete": true}'),
        });
    };
});

afterEach(() => {
    global.fetch = realFetch;
    localStorage.clear();
});

test("TC-F39: an API call sends Firebase's fresh token, not the expired saved one", async () => {
    await getProfile();
    expect(sentHeaders.Authorization).toBe("Bearer fresh-token");
    // I also save it so the next call starts from the fresh one
    expect(localStorage.getItem("token")).toBe("fresh-token");
});

test("TC-F40: if Firebase can't load, the saved token is still sent", async () => {
    mockState.loadFails = true;
    await getProfile();
    expect(sentHeaders.Authorization).toBe("Bearer expired-token");
});

test("TC-F41: without Firebase settings, the saved token is sent as before", async () => {
    mockState.configured = false;
    await getProfile();
    expect(sentHeaders.Authorization).toBe("Bearer expired-token");
});

test("a token is only handed out for the account that was asked for", async () => {
    await expect(tokenFor("abc")).resolves.toBe("fresh-token");
    await expect(tokenFor("someone-else")).resolves.toBeNull();
});
