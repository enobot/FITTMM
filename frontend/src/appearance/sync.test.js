import { getState, initTheme, setMode, setUser, update } from "../theme";
import { applyUserSession, clearAllLocalUserData } from "../utils/fittmmStorage";
import { addPalette, emptyDocument, setActive } from "./document";
import { generatePalette } from "./palette";
import { getSyncStatus, startSync, syncNow } from "./sync";

// Which account Firebase has signed in, as the token helper would see it
let mockSignedIn = null;
jest.mock("../auth/token", () => ({
    currentToken: () => Promise.resolve(`token-${mockSignedIn}`),
    tokenFor: (uid) => Promise.resolve(uid === mockSignedIn ? `token-${uid}` : null),
}));

const OLD = "2026-01-01T00:00:00Z";
const realFetch = global.fetch;
let server;
let stop = () => {};

// A small stand-in for the API: one record, refused when the revision is old
function fakeServer() {
    const state = { revision: 0, document: null, puts: 0, status: null, beforeReply: null };
    const reply = (status, body) => ({ ok: status < 300, status, text: () => Promise.resolve(JSON.stringify(body)) });
    state.tokens = [];
    global.fetch = async (url, options) => {
        state.tokens.push(options.headers.Authorization);
        if (state.status === "offline") throw new TypeError("Failed to fetch");
        if (state.status) return reply(state.status, { detail: "nope" });
        if (options.method !== "PUT") return reply(200, { revision: state.revision, document: state.document });
        state.puts += 1;
        const body = JSON.parse(options.body);
        const hook = state.beforeReply;
        state.beforeReply = null;
        if (hook) await hook();
        if (body.baseRevision !== state.revision) {
            return reply(409, { revision: state.revision, document: state.document });
        }
        state.revision += 1;
        state.document = body.document;
        return reply(200, { revision: state.revision, document: state.document });
    };
    return state;
}

const add = (name) => update((doc) => {
    const next = addPalette(doc, { name, ...generatePalette("#1F4FBF") }, new Date().toISOString());
    return setActive(next, next.palettes[next.palettes.length - 1].id, new Date().toISOString());
});
const names = (doc) => doc.palettes.map((p) => p.name).sort();
const other = (name) => addPalette(emptyDocument(), { name, ...generatePalette("#D7263D") }, OLD);

const signIn = async (id) => {
    stop();
    setUser(id);
    mockSignedIn = `uid-${id}`;
    stop = startSync(id, mockSignedIn);
    return syncNow();
};

beforeEach(() => {
    localStorage.clear();
    server = fakeServer();
    initTheme();
    setUser(null);
});

afterEach(() => {
    stop();
    global.fetch = realFetch;
});

test("first sync with no record uploads", async () => {
    await signIn(7);
    expect(server.revision).toBe(1);
    expect(getState().record).toMatchObject({ revision: 1, dirty: false });
});

test("existing record wins over an untouched browser", async () => {
    server.revision = 4;
    server.document = { ...other("Laptop"), mode: "dark", settingsUpdatedAt: OLD };
    await signIn(7);
    expect(getState().mode).toBe("dark");
    expect(names(getState().document)).toEqual(["Laptop"]);
    expect(server.puts).toBe(0);
});

test("409 merges and saves both palettes", async () => {
    await signIn(7);
    add("Mine");
    server.beforeReply = () => {
        server.revision += 1;
        server.document = other("Theirs");
    };
    expect((await syncNow()).status).toBe("saved");
    expect(names(server.document)).toEqual(["Mine", "Theirs"]);
    expect(names(getState().document)).toEqual(["Mine", "Theirs"]);
    expect(getState().record.dirty).toBe(false);
});

test("offline keeps the change marked unsent and sends it when back online", async () => {
    await signIn(7);
    server.status = "offline";
    add("Mine");
    expect((await syncNow()).status).toBe("offline");
    expect(getState().record.dirty).toBe(true);
    server.status = null;
    window.dispatchEvent(new Event("online"));
    await syncNow();
    expect(names(server.document)).toEqual(["Mine"]);
    expect(getState().record.dirty).toBe(false);
});

test("404 and 500 keep the local copy", async () => {
    await signIn(7);
    add("Mine");
    server.status = 404;
    expect((await syncNow()).status).toBe("unavailable");
    server.status = 500;
    expect((await syncNow()).status).toBe("offline");
    expect(names(getState().document)).toEqual(["Mine"]);
    expect(getState().record.dirty).toBe(true);
    expect(getSyncStatus().status).toBe("offline");
});

test("an edit during a save is sent next", async () => {
    await signIn(7);
    add("First");
    server.beforeReply = () => add("Second");
    await syncNow();
    expect(names(server.document)).toEqual(["First", "Second"]);
    expect(getState().record.dirty).toBe(false);
});

test("a late answer after sign-out is ignored", async () => {
    await signIn(7);
    add("Mine");
    server.beforeReply = () => {
        stop();
        setUser(null);
    };
    await syncNow();
    expect(getState().record).toBeNull();
    expect(JSON.parse(localStorage.getItem("fittmm_appearance:7")).dirty).toBe(true);
});

test("switching accounts keeps unsent palettes and never shows them to the new account", async () => {
    applyUserSession({ id: 7 });
    await signIn(7);
    server.status = "offline";
    add("Private");
    await syncNow();

    server = fakeServer();
    applyUserSession({ id: 8 });
    await signIn(8);
    expect(getState().document.palettes).toEqual([]);
    expect(server.document.palettes).toEqual([]);
    expect(localStorage.getItem("fittmm_appearance:7")).toContain("Private");

    // A copy with nothing unsent is not needed once someone else signs in
    applyUserSession({ id: 9 });
    expect(localStorage.getItem("fittmm_appearance:8")).toBeNull();
    clearAllLocalUserData(7);
    expect(localStorage.getItem("fittmm_appearance:7")).toBeNull();
});

test("data removed elsewhere clears this browser's older palettes", async () => {
    await signIn(7);
    add("Before");
    await syncNow();
    const resetAt = new Date(Date.now() + 1000).toISOString();
    server.revision += 1;
    server.document = { ...emptyDocument(), resetAt, settingsUpdatedAt: resetAt };
    setMode("dark");
    await syncNow();
    expect(getState().document.palettes).toEqual([]);
});

test("a newer saved format is never overwritten", async () => {
    server.revision = 2;
    server.document = { schemaVersion: 2 };
    expect((await signIn(7)).status).toBe("readonly");
    setMode("dark");
    await syncNow();
    expect(server.puts).toBe(0);
});

// Holds the next save in the air until release() is called
const holdNextSave = () => {
    let release;
    server.beforeReply = () => new Promise((resolve) => { release = resolve; });
    return () => release();
};
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

test("restarting sync during a save does not run a second one beside it", async () => {
    await signIn(7);
    add("Mine");
    const release = holdNextSave();
    const first = syncNow();
    await settle();
    stop();
    stop = startSync(7, "uid-7");
    await settle();
    expect(server.puts).toBe(2);
    release();
    await first;
    expect(getState().record.dirty).toBe(false);
});

test("a finished run for the previous account does not let the new one overlap", async () => {
    await signIn(7);
    add("Mine");
    const releaseOld = holdNextSave();
    const old = syncNow();
    await settle();

    server = fakeServer();
    const releaseNew = holdNextSave();
    stop();
    setUser(8);
    mockSignedIn = "uid-8";
    stop = startSync(8, mockSignedIn);
    await settle();
    releaseOld();
    await old;
    syncNow();
    await settle();
    expect(server.puts).toBe(1);
    releaseNew();
    await syncNow();
});

test("a replaced palette is still reported after a later sync", async () => {
    await signIn(7);
    add("Mine");
    await syncNow();
    const theirs = { ...server.document.palettes[0], name: "Theirs", updatedAt: new Date(Date.now() + 60000).toISOString() };
    server.revision += 1;
    server.document = { ...server.document, palettes: [theirs] };
    update((doc) => ({ ...doc, palettes: [{ ...doc.palettes[0], name: "Older edit", updatedAt: new Date(Date.now() + 1000).toISOString() }] }));
    await syncNow();
    expect(getSyncStatus().overwritten).toEqual(["Older edit"]);
    await syncNow();
    expect(getSyncStatus().overwritten).toEqual(["Older edit"]);
});

// Firebase can switch accounts before the page has caught up
test("nothing is sent once another account is signed in", async () => {
    await signIn(7);
    add("Private");
    mockSignedIn = "uid-8";
    server.tokens = [];
    await syncNow();
    expect(server.tokens).toEqual([]);
    expect(getState().record.dirty).toBe(true);
});

test("both halves of a round trip use the same account's token", async () => {
    await signIn(7);
    add("Private");
    server.tokens = [];
    server.beforeReply = () => {};
    const sending = syncNow();
    const stored = global.fetch;
    global.fetch = (url, options) => {
        const answer = stored(url, options);
        mockSignedIn = "uid-8";
        return answer;
    };
    await sending;
    expect(new Set(server.tokens)).toEqual(new Set(["Bearer token-uid-7"]));
});

test("a newer saved format shows the default look but keeps the local copy", async () => {
    await signIn(7);
    server.status = "offline";
    add("Unsent");
    await syncNow();
    server.status = null;
    server.revision += 1;
    server.document = { schemaVersion: 2 };
    await syncNow();
    expect(document.documentElement.style.getPropertyValue("--action")).toBe("");
    expect(getState().document.palettes).toEqual([]);
    expect(localStorage.getItem("fittmm_appearance:7")).toContain("Unsent");
});
