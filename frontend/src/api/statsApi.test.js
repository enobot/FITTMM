import { recordVisit, trackingRefused, utcDay, visitIsDue, visitorId } from "./statsApi";
import { currentToken } from "../auth/token";

jest.mock("../auth/token", () => ({ currentToken: jest.fn() }));

function memoryStorage() {
    const items = {};
    return {
        getItem: (key) => (key in items ? items[key] : null),
        setItem: (key, value) => {
            items[key] = String(value);
        },
        items,
    };
}

const NOON = new Date("2026-12-07T12:00:00Z");
const NEXT_DAY = new Date("2026-12-08T00:30:00Z");
const PLAIN_BROWSER = {};

function okFetch() {
    return jest.fn(async () => ({ ok: true, status: 204 }));
}

// Create React App resets mocks before every test, so I set the token here
beforeEach(() => {
    currentToken.mockResolvedValue("signed-in-token");
});

afterEach(() => {
    delete global.fetch;
});

test("a visit is due on a new day, and once more the first time that day someone signs in", () => {
    expect(visitIsDue(null, "2026-12-07", false)).toBe(true);
    expect(visitIsDue("2026-12-07:out", "2026-12-07", false)).toBe(false);
    expect(visitIsDue("2026-12-07:out", "2026-12-07", true)).toBe(true);
    expect(visitIsDue("2026-12-07:in", "2026-12-07", true)).toBe(false);
    expect(visitIsDue("2026-12-07:in", "2026-12-07", false)).toBe(false);
    expect(visitIsDue("2026-12-06:in", "2026-12-07", false)).toBe(true);
});

test("days are counted in UTC like the API", () => {
    expect(utcDay(new Date("2026-12-07T23:59:00-08:00"))).toBe("2026-12-08");
});

test("Global Privacy Control and Do Not Track turn counting off", () => {
    expect(trackingRefused({ globalPrivacyControl: true })).toBe(true);
    expect(trackingRefused({ doNotTrack: "1" })).toBe(true);
    expect(trackingRefused({ doNotTrack: "0" })).toBe(false);
    expect(trackingRefused(PLAIN_BROWSER)).toBe(false);
});

test("the visitor ID is made once and kept", () => {
    const storage = memoryStorage();
    const first = visitorId(storage);
    expect(first).toMatch(/^[A-Za-z0-9-]{16,64}$/);
    expect(visitorId(storage)).toBe(first);
});

test("one visit is sent per day, without a token when signed out", async () => {
    const storage = memoryStorage();
    global.fetch = okFetch();

    expect(await recordVisit(false, { storage, now: NOON, nav: PLAIN_BROWSER })).toBe(true);
    expect(await recordVisit(false, { storage, now: NOON, nav: PLAIN_BROWSER })).toBe(false);
    expect(global.fetch).toHaveBeenCalledTimes(1);

    const [url, options] = global.fetch.mock.calls[0];
    expect(url).toMatch(/\/stats\/visit$/);
    expect(options.method).toBe("POST");
    expect(options.headers.Authorization).toBeUndefined();
    expect(JSON.parse(options.body)).toEqual({ platform: "web", visitor_id: storage.items["fittmm.visitorId"] });

    expect(await recordVisit(false, { storage, now: NEXT_DAY, nav: PLAIN_BROWSER })).toBe(true);
    expect(global.fetch).toHaveBeenCalledTimes(2);
});

test("signing in later the same day sends the visit again with the token", async () => {
    const storage = memoryStorage();
    global.fetch = okFetch();
    await recordVisit(false, { storage, now: NOON, nav: PLAIN_BROWSER });
    expect(await recordVisit(true, { storage, now: NOON, nav: PLAIN_BROWSER })).toBe(true);
    expect(global.fetch.mock.calls[1][1].headers.Authorization).toBe("Bearer signed-in-token");
    expect(await recordVisit(true, { storage, now: NOON, nav: PLAIN_BROWSER })).toBe(false);
});

test("nothing is sent when the browser asks not to be tracked", async () => {
    const storage = memoryStorage();
    global.fetch = okFetch();
    expect(await recordVisit(false, { storage, now: NOON, nav: { globalPrivacyControl: true } })).toBe(false);
    expect(global.fetch).not.toHaveBeenCalled();
    expect(storage.items["fittmm.visitorId"]).toBeUndefined();
});

test("a failed or unreachable API never throws and tries again next time", async () => {
    const storage = memoryStorage();
    global.fetch = jest.fn(async () => ({ ok: false, status: 500 }));
    expect(await recordVisit(false, { storage, now: NOON, nav: PLAIN_BROWSER })).toBe(false);
    expect(storage.items["fittmm.lastVisit"]).toBeUndefined();

    global.fetch = jest.fn(async () => {
        throw new TypeError("Failed to fetch");
    });
    await expect(recordVisit(false, { storage, now: NOON, nav: PLAIN_BROWSER })).resolves.toBe(false);

    global.fetch = okFetch();
    expect(await recordVisit(false, { storage, now: NOON, nav: PLAIN_BROWSER })).toBe(true);
});
