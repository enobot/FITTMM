import { API_BASE_URL } from "../apiConfig";
import { apiRequest } from "./accountApi";
import { currentToken } from "../auth/token";

/**
 * Visitor counts. The first time someone opens the site I make a random ID
 * and keep it in this browser, then tell the API "the website was opened"
 * at most once a day (plus once more the first time that day they're signed
 * in, so the visit can be tied to their account). Nothing else is sent: no
 * name, no email, no list of pages.
 */
const VISITOR_KEY = "fittmm.visitorId";
const LAST_VISIT_KEY = "fittmm.lastVisit";

// The API files visits under the UTC day, so I count days the same way
export function utcDay(now = new Date()) {
    return now.toISOString().slice(0, 10);
}

export function visitIsDue(lastVisit, day, signedIn) {
    if (!lastVisit) return true;
    const [lastDay, lastState] = lastVisit.split(":");
    if (lastDay !== day) return true;
    return signedIn && lastState !== "in";
}

// Browsers can say "don't track me" (Global Privacy Control or Do Not Track), and I respect that
export function trackingRefused(nav = window.navigator) {
    return nav.globalPrivacyControl === true || nav.doNotTrack === "1";
}

// The ID only has to be unique, not secret, so without Web Crypto Math.random will do
function makeId() {
    const cryptoApi = typeof window !== "undefined" ? window.crypto : undefined;
    if (cryptoApi?.randomUUID) return cryptoApi.randomUUID();
    const bytes = new Uint8Array(16);
    if (cryptoApi?.getRandomValues) {
        cryptoApi.getRandomValues(bytes);
    } else {
        for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
    }
    return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

export function visitorId(storage = window.localStorage) {
    let id = storage.getItem(VISITOR_KEY);
    if (!id) {
        id = makeId();
        storage.setItem(VISITOR_KEY, id);
    }
    return id;
}

/** Returns true when a visit was sent. Never throws: counting must not get in the way of the site. */
export async function recordVisit(signedIn, { storage = window.localStorage, now = new Date(), nav = window.navigator } = {}) {
    try {
        if (trackingRefused(nav)) return false;
        const day = utcDay(now);
        if (!visitIsDue(storage.getItem(LAST_VISIT_KEY), day, signedIn)) return false;
        const headers = { "Content-Type": "application/json" };
        const token = signedIn ? await currentToken() : null;
        if (token) headers.Authorization = `Bearer ${token}`;
        const res = await fetch(`${API_BASE_URL}/stats/visit`, {
            method: "POST",
            headers,
            body: JSON.stringify({ platform: "web", visitor_id: visitorId(storage) }),
        });
        if (!res.ok) return false;
        storage.setItem(LAST_VISIT_KEY, `${day}:${signedIn ? "in" : "out"}`);
        return true;
    } catch (_) {
        return false;
    }
}

/** Visitor totals per app and a day-by-day list. Only the site owner's account may read them. */
export const getVisitCounts = (days = 30) => apiRequest(`/stats/visits?days=${days}`);
