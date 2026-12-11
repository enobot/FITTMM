// Keeps the browser's copy and the account's copy the same. The browser copy is
// always usable on its own, so a failed request never loses anything.
import { getAppearance, saveAppearance } from "../api/accountApi";
import { tokenFor } from "../auth/token";
import { getState, replaceState, subscribe } from "../theme";
import { emptyDocument, parseDocument } from "./document";
import { mergeDocuments } from "./merge";

const DELAY_MS = 1000;
const MAX_CONFLICTS = 3;

let activeUser = null;
let activeUid = null; // the same account, as Firebase knows it
// One run per account, kept across restarts so two can never overlap
const running = new Map();
let again = false;
let status = { status: "idle", overwritten: [] };
const statusListeners = new Set();

export const getSyncStatus = () => status;

export function subscribeSync(listener) {
    statusListeners.add(listener);
    return () => statusListeners.delete(listener);
}

function setStatus(next) {
    status = next;
    statusListeners.forEach((listener) => listener());
}

// Someone may sign out or switch accounts while a request is in the air
const stillCurrent = (userId) => activeUser === userId && getState().userId === userId;

function adopt(record, document, revision, dirty) {
    replaceState({ ...record, document, revision, dirty, syncedAt: new Date().toISOString() });
}

/** One round trip. Returns a result, or null when there is more to send. */
async function exchange(userId, uid, overwritten) {
    // One token for the whole round trip, so both halves are the same account
    const token = await tokenFor(uid);
    if (!token) return { status: "idle" };
    const remote = await getAppearance(token);
    if (!stillCurrent(userId)) return { status: "idle" };

    const record = getState().record;
    let document = record.document;
    if (remote.document) {
        const parsed = parseDocument(remote.document);
        if (parsed.status === "newer") {
            // I show the default look. Read-only means the stored copy, with
            // anything unsent in it, is not written over
            replaceState({ ...record, document: emptyDocument(record.document.mode), readOnly: true });
            return { status: "readonly" };
        }
        if (parsed.status !== "ok") return { status: "unavailable" };
        // Nothing of mine is waiting, so the account's copy is simply the truth
        if (!record.dirty) {
            adopt(record, parsed.document, remote.revision, false);
            return { status: "saved" };
        }
        const merged = mergeDocuments(record.document, parsed.document, record.syncedAt);
        document = merged.document;
        merged.overwritten.forEach((name) => overwritten.add(name));
    }

    const sentFrom = record.document;
    const saved = await saveAppearance(remote.revision, document, token);
    if (!stillCurrent(userId)) return { status: "idle" };

    const now = getState().record;
    const result = parseDocument(saved.document);
    if (result.status !== "ok") return { status: "unavailable" };
    if (now.document !== sentFrom) {
        // I edited something while it was saving, so that still has to go
        const merged = mergeDocuments(now.document, result.document, now.syncedAt);
        adopt(now, merged.document, saved.revision, true);
        return null;
    }
    adopt(now, result.document, saved.revision, false);
    return { status: "saved" };
}

async function run(userId, uid) {
    const overwritten = new Set();
    let conflicts = 0;
    let result = null;
    while (!result) {
        const state = getState();
        if (!stillCurrent(userId) || !state.record) return { status: "idle", overwritten: [] };
        if (state.readOnly) {
            result = { status: "readonly" };
            break;
        }
        try {
            result = await exchange(userId, uid, overwritten);
        } catch (error) {
            if (error.status === 409 && conflicts < MAX_CONFLICTS) conflicts += 1;
            else if (error.status === 404) result = { status: "unavailable" };
            else if (error.status === 422 || error.status === 413) result = { status: "rejected" };
            else result = { status: "offline" };
        }
    }
    return { ...result, overwritten: [...overwritten] };
}

export function syncNow() {
    if (activeUser == null) return Promise.resolve({ status: "idle", overwritten: [] });
    const userId = activeUser;
    const uid = activeUid;
    if (running.has(userId)) {
        again = true;
        return running.get(userId);
    }
    const started = (async () => {
        let result;
        do {
            again = false;
            result = await run(userId, uid);
            if (stillCurrent(userId)) {
                // A later run must not take away the notice that an edit was replaced
                const overwritten = [...new Set([...status.overwritten, ...result.overwritten])];
                setStatus({ ...result, overwritten });
            }
        } while (again && result.status === "saved" && getState().record?.dirty);
        return result;
    })().finally(() => {
        running.delete(userId);
    });
    running.set(userId, started);
    return started;
}

/** Syncs now, after every change and when the connection returns. */
export function startSync(userId, uid) {
    activeUser = userId;
    activeUid = uid;
    setStatus({ status: "idle", overwritten: [] });
    let timer = null;
    let seen = getState().record?.document;
    const unsubscribe = subscribe(() => {
        const { record } = getState();
        if (!record?.dirty || record.document === seen) return;
        seen = record.document;
        clearTimeout(timer);
        timer = setTimeout(syncNow, DELAY_MS);
    });
    window.addEventListener("online", syncNow);
    syncNow();
    return () => {
        clearTimeout(timer);
        unsubscribe();
        window.removeEventListener("online", syncNow);
        if (activeUser === userId) activeUser = null;
    };
}
