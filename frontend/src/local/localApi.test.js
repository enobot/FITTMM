/**
 * @jest-environment node
 *
 * The browser-storage API used by standalone builds. Cases follow
 * backend/tests/test_accounts_and_tracking.py so both behave the same.
 */
import { installBrowserStandIns, resetStorage } from "./testSetup";

installBrowserStandIns();

const { getLocalAuth } = require("./localAuth");
const { localRequest } = require("./localApi");

const { auth, fb } = getLocalAuth();
const PASSWORD = "Lift2026ok";

async function signUp(email) {
  await fb.createUserWithEmailAndPassword(auth, email, PASSWORD);
  return auth.currentUser.getIdToken();
}

/** One account is signed in per browser; signing in as another signs the first out. */
async function signIn(email) {
  await fb.signInWithEmailAndPassword(auth, email, PASSWORD);
  return auth.currentUser.getIdToken();
}

function call(token, method, url, body) {
  return localRequest(url, {
    method,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

function isoDaysFromToday(days) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

beforeEach(() => {
  resetStorage();
});

test("TC-S10: requests without a valid token get 401", async () => {
  expect((await call(null, "GET", "/profile")).status).toBe(401);
  expect((await call("local.not-a-real-token", "GET", "/profile")).status).toBe(401);
});

test("TC-S11: profile age, BMI and completeness", async () => {
  const token = await signUp("profile@example.test");
  let res = await call(token, "PATCH", "/profile", {
    fname: " Sam ",
    lname: "Lifter",
    date_of_birth: "1995-06-01",
    height: 65,
    weight: 150,
  });
  expect(res.status).toBe(200);
  const today = new Date();
  const expectedAge =
    today.getFullYear() - 1995 - (today.getMonth() + 1 < 6 || (today.getMonth() + 1 === 6 && today.getDate() < 1) ? 1 : 0);
  expect(res.data.fname).toBe("Sam");
  expect(res.data.age).toBe(expectedAge);
  expect(res.data.bmi).toBe(Math.round(((703 * 150) / 65 ** 2) * 10) / 10);
  expect(res.data.bmi_category).toBe("Overweight");
  expect(res.data.profile_complete).toBe(true);

  res = await call(token, "PATCH", "/profile", { height: 70, unit_system: "metric", goal_weight: 140 });
  expect(res.data.bmi_category).toBe("Healthy weight");
  expect(res.data.unit_system).toBe("metric");
  expect(res.data.goal_weight).toBe(140);
});

test("TC-S12: profile rejects bad birthdays, units and out-of-range numbers", async () => {
  const token = await signUp("rules@example.test");
  const tooYoung = `${new Date().getFullYear() - 10}-01-01`;
  expect((await call(token, "PATCH", "/profile", { date_of_birth: isoDaysFromToday(1) })).status).toBe(422);
  expect((await call(token, "PATCH", "/profile", { date_of_birth: tooYoung })).status).toBe(422);
  expect((await call(token, "PATCH", "/profile", { date_of_birth: "1995-02-30" })).status).toBe(422);
  expect((await call(token, "PATCH", "/profile", { unit_system: "furlongs" })).status).toBe(422);
  expect((await call(token, "PATCH", "/profile", { height: 5 })).status).toBe(422);
  expect((await call(token, "PATCH", "/profile", { weight: 5000 })).status).toBe(422);
});

test("TC-S13: weight history keeps older entries and same-day updates replace today's", async () => {
  const token = await signUp("weights@example.test");
  await call(token, "PATCH", "/profile", { weight: 150 });
  await call(token, "POST", "/profile/weights", { weight: 160, recorded_on: isoDaysFromToday(-30) });
  let p = (await call(token, "GET", "/profile")).data;
  expect(p.weight).toBe(150);
  expect(p.previous_weight).toBe(160);

  await call(token, "PATCH", "/profile", { weight: 148 });
  const entries = (await call(token, "GET", "/profile/weights")).data;
  expect(entries.map((e) => e.weight)).toEqual([148, 160]);

  await call(token, "DELETE", `/profile/weights/${entries[0].id}`);
  p = (await call(token, "GET", "/profile")).data;
  expect(p.weight).toBe(160);
  expect((await call(token, "DELETE", "/profile/weights/9999")).status).toBe(404);
  expect((await call(token, "POST", "/profile/weights", { weight: 150, recorded_on: isoDaysFromToday(2) })).status).toBe(
    422
  );
});

test("TC-S14: the library has 876 exercises with photos, steps and form pointers", async () => {
  const token = await signUp("library@example.test");
  const list = (await call(token, "GET", "/workout/exercises")).data;
  const library = list.filter((e) => e.slug);
  expect(library).toHaveLength(876);
  const squat = library.find((e) => e.name === "Barbell Squat");
  expect(squat.image).toMatch(/^https:\/\/cdn\.jsdelivr\.net\/gh\/yuhonas\/free-exercise-db@.+\.jpg$/);
  expect(squat.images).toHaveLength(2);
  expect(squat.body_part).toBe("legs");

  const detail = (await call(token, "GET", `/workout/exercises/${squat.id}`)).data;
  expect(detail.instructions.length).toBeGreaterThanOrEqual(3);
  expect(detail.tips.some((t) => t.includes("knees"))).toBe(true);
  expect(detail.video_query).toBe("how to do Barbell Squat proper form");

  const videos = (await call(token, "GET", `/workout/exercises/${squat.id}/videos`)).data;
  expect(videos.configured).toBe(false);
  expect(videos.search_url.startsWith("https://www.youtube.com/results?search_query=how+to+do+barbell+squat")).toBe(true);

  const chest = (await call(token, "GET", "/workout/exercises?body_part=chest")).data;
  expect(chest.length).toBeGreaterThan(0);
  expect(chest.every((e) => e.body_part === "chest")).toBe(true);
  expect((await call(token, "GET", "/workout/exercises/123456789")).status).toBe(404);
});

test("TC-S15: custom exercise names are per account; library names are taken", async () => {
  const body = { name: "My Cable Thing", body_part: "Back" };
  let a = await signUp("a@example.test");
  const created = await call(a, "POST", "/workout/exercises", body);
  expect(created.status).toBe(200);
  expect(created.data.body_part).toBe("back");

  const b = await signUp("b@example.test");
  // Signing in as b signed a out, so a's old token no longer works
  expect((await call(a, "GET", "/profile")).status).toBe(401);
  expect((await call(b, "POST", "/workout/exercises", body)).status).toBe(200);
  expect((await call(b, "POST", "/workout/exercises", { name: "barbell squat" })).status).toBe(400);
  expect((await call(b, "POST", "/workout/exercises", { name: "   " })).status).toBe(400);
  // b can't open a's exercise
  expect((await call(b, "GET", `/workout/exercises/${created.data.id}`)).status).toBe(404);

  a = await signIn("a@example.test");
  expect((await call(a, "POST", "/workout/exercises", body)).status).toBe(400);
});

test("TC-S16: plans save, reload and reject unknown exercises or days", async () => {
  const token = await signUp("plan@example.test");
  expect((await call(token, "GET", "/workout/plan")).status).toBe(404);
  const squat = (await call(token, "GET", "/workout/exercises?q=barbell squat")).data[0];
  const plan = {
    name: "Legs",
    description: "",
    workouts: [{ name: "Weekly", description: "", workout_exercises: [{ exerciseid: squat.id, day_of_week: 1 }] }],
  };
  const saved = await call(token, "PUT", "/workout/plan", plan);
  expect(saved.status).toBe(200);
  const loaded = (await call(token, "GET", "/workout/plan")).data;
  expect(loaded.name).toBe("Legs");
  expect(loaded.workouts[0].workout_exercises[0]).toMatchObject({ name: squat.name, day_of_week: 1 });

  const badDay = { ...plan, workouts: [{ ...plan.workouts[0], workout_exercises: [{ exerciseid: squat.id, day_of_week: 7 }] }] };
  expect((await call(token, "PUT", "/workout/plan", badDay)).status).toBe(400);
  const badExercise = { ...plan, workouts: [{ ...plan.workouts[0], workout_exercises: [{ exerciseid: 999999, day_of_week: 1 }] }] };
  expect((await call(token, "PUT", "/workout/plan", badExercise)).status).toBe(404);
  // A rejected save leaves the old plan in place
  expect((await call(token, "GET", "/workout/plan")).data.name).toBe("Legs");
});

test("TC-S17: sessions and volume, with everyday names borrowing library body parts", async () => {
  const token = await signUp("volume@example.test");
  await call(token, "POST", "/workout/exercises", { name: "Hip Thrusts" });
  const payload = {
    day: "Tuesday",
    date: "2026-10-27T18:00:00.000Z",
    local_date: "2026-10-27",
    exercises: [
      { name: "Hip Thrusts", sets: [{ set: 1, reps: 10, weightLbs: 225 }] },
      { name: "Mystery Move", sets: [{ set: 1, reps: 10, weightLbs: 10 }] },
    ],
  };
  expect((await call(token, "POST", "/workout/sessions", { payload })).status).toBe(200);
  expect((await call(token, "POST", "/workout/sessions", { payload: [] })).status).toBe(422);
  expect((await call(token, "GET", "/workout/sessions")).data).toHaveLength(1);

  const v = (await call(token, "GET", "/workout/volume?days=7&today=2026-10-27&tz_offset=420")).data;
  const parts = Object.fromEntries(v.by_body_part.map((p) => [p.body_part, p.volume]));
  expect(parts).toEqual({ glutes: 2250, other: 100 });
  expect((await call(token, "GET", "/workout/volume?days=0")).status).toBe(422);
  expect((await call(token, "GET", "/workout/volume?days=7&today=not-a-date")).status).toBe(422);
});

test("TC-S18: accounts can't see each other's data", async () => {
  let a = await signUp("owner@example.test");
  await call(a, "PATCH", "/profile", { fname: "Owner", weight: 150 });
  await call(a, "POST", "/workout/sessions", { payload: { exercises: [] } });
  const aWeightId = (await call(a, "GET", "/profile/weights")).data[0].id;

  const b = await signUp("other@example.test");
  expect((await call(b, "GET", "/profile")).data.fname).toBe("");
  expect((await call(b, "GET", "/profile/weights")).data).toEqual([]);
  expect((await call(b, "GET", "/workout/sessions")).data).toEqual([]);
  expect((await call(b, "DELETE", `/profile/weights/${aWeightId}`)).status).toBe(404);

  a = await signIn("owner@example.test");
  expect((await call(a, "GET", "/profile/weights")).data).toHaveLength(1);
  expect((await call(a, "GET", "/workout/sessions")).data).toHaveLength(1);
});

test("TC-S19: removing all data keeps the account; deleting removes everything", async () => {
  const token = await signUp("wipe@example.test");
  await call(token, "PATCH", "/profile", { fname: "Wipe", date_of_birth: "1995-06-01", height: 65, weight: 151 });
  expect((await call(token, "DELETE", "/auth/me/data")).status).toBe(200);
  expect((await call(token, "GET", "/profile/weights")).data).toEqual([]);
  const p = (await call(token, "GET", "/profile")).data;
  expect(p.fname).toBe("Wipe");
  expect([p.weight, p.age, p.profile_complete]).toEqual([null, null, false]);

  expect((await call(token, "DELETE", "/auth/me")).status).toBe(200);
  await auth.currentUser.delete();
  expect((await call(token, "GET", "/auth/me")).status).toBe(401);
});

test("TC-S20: the old BMI endpoint still answers", async () => {
  const res = await localRequest("/api/calculate-bmi", { method: "POST", body: JSON.stringify({ weight: 70, height: 1.75 }) });
  expect(res).toEqual({ status: 200, data: { bmi: 22.86 } });
});
