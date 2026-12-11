import { addWeight, updateProfile } from "./accountApi";

// I catch what each call sends instead of reaching the real server. Plain
// values instead of jest.fn() because Create React App resets those.
const realFetch = global.fetch;
let sentBody = null;

beforeEach(() => {
    sentBody = null;
    // 11:30 pm on Dec 4 where the user is. The server's UTC clock can already
    // say Dec 5 at this hour, so the app has to send the user's own date.
    jest.useFakeTimers();
    jest.setSystemTime(new Date(2026, 11, 4, 23, 30));
    global.fetch = (url, options) => {
        sentBody = JSON.parse(options.body);
        return Promise.resolve({ ok: true, status: 200, text: () => Promise.resolve("{}") });
    };
});

afterEach(() => {
    jest.useRealTimers();
    global.fetch = realFetch;
});

test("TC-F42: saving a new weight in the profile sends the user's own date", async () => {
    await updateProfile({ weight: 150, height: 66 });
    expect(sentBody).toEqual({ weight: 150, height: 66, recorded_on: "2026-12-04" });
});

test("TC-F43: a profile save without a weight sends no date", async () => {
    await updateProfile({ height: 66 });
    expect(sentBody).toEqual({ height: 66 });
});

test("TC-F44: logging a weight without a date uses the user's today", async () => {
    await addWeight(150);
    expect(sentBody).toEqual({ weight: 150, recorded_on: "2026-12-04" });
    await addWeight(149, "");
    expect(sentBody).toEqual({ weight: 149, recorded_on: "2026-12-04" });
    await addWeight(148, "2026-11-30");
    expect(sentBody).toEqual({ weight: 148, recorded_on: "2026-11-30" });
});
