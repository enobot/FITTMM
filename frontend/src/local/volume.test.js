/**
 * @jest-environment node
 *
 * The same cases as backend/tests (TC20, TC21), so standalone builds report
 * the same volume numbers as the API.
 */
import { computeVolume, estimated1rm, sessionDate, weekStart } from "./volume";

function workout(day, exercises) {
  return {
    logged_at: `${day}T18:00:00`,
    payload: {
      day: "Tuesday",
      date: `${day}T18:00:00+00:00`,
      local_date: day,
      exercises: exercises.map(([name, sets]) => ({
        name,
        sets: sets.map(([reps, weightLbs], i) => ({ set: i + 1, reps, weightLbs })),
      })),
    },
  };
}

const bodyParts = { "barbell squat": "legs", pushups: "chest" };
const bodyPartOf = (name) => bodyParts[name.toLowerCase()] || null;

test("TC-S1: volume summary matches the API's totals, bests and splits", () => {
  const today = "2026-10-27"; // a Tuesday
  const sessions = [
    workout(today, [
      ["Barbell Squat", [[5, 200], [5, 200]]], // 2000
      ["Pushups", [[20, 0]]], // bodyweight: sets count, no volume
    ]),
    workout("2026-10-20", [["Barbell Squat", [[3, 225]]]]), // 675, last week
  ];
  const v = computeVolume(sessions, bodyPartOf, 30, today);

  expect(v.total_volume).toBe(2675);
  expect([v.workouts, v.sets, v.reps]).toEqual([2, 4, 33]);
  expect([v.this_week, v.last_week]).toEqual([2000, 675]);
  const squat = v.by_exercise.find((e) => e.name === "Barbell Squat");
  expect(squat.best_weight).toBe(225);
  expect(squat.best_set_reps).toBe(3);
  expect(squat.estimated_1rm).toBe(Math.round(225 * (1 + 3 / 30) * 10) / 10);
  expect(squat.body_part).toBe("legs");
  expect(v.by_body_part[0]).toEqual({ body_part: "legs", volume: 2675, sets: 3 });
  expect(v.daily).toHaveLength(30);
  expect(v.daily[29]).toEqual({ date: today, volume: 2000 });
  expect(v.weekly[v.weekly.length - 1]).toEqual({ week_start: "2026-10-25", volume: 2000, workouts: 1 });
});

test("TC-S2: the day a session counts on follows the user's timezone", () => {
  // 03:30 UTC on Oct 28 is 8:30 pm on Oct 27 in California (UTC-7, offset 420)
  const payload = { date: "2026-10-28T03:30:00.000Z" };
  expect(sessionDate(payload, null, 420)).toBe("2026-10-27");
  expect(sessionDate(payload, null, 0)).toBe("2026-10-28");
  expect(sessionDate({ local_date: "2026-10-20", ...payload }, null, 420)).toBe("2026-10-20");
  // A logged time without a zone is UTC, as in the API
  expect(sessionDate({}, "2026-10-28T03:30:00", 420)).toBe("2026-10-27");
  expect(estimated1rm(100, 1)).toBe(100);
  expect(estimated1rm(100, 0)).toBe(0);
  const summary = computeVolume([{ payload, logged_at: null }], () => null, 7, "2026-10-27", 420);
  expect(summary.workouts).toBe(0); // a session with no sets is not a workout
});

test("TC-S3: weeks start on Sunday; future, negative and malformed sets are ignored", () => {
  expect(weekStart("2026-10-27")).toBe("2026-10-25");
  expect(weekStart("2026-10-25")).toBe("2026-10-25");
  const sessions = [
    workout("2026-10-28", [["Barbell Squat", [[5, 100]]]]), // after "today"
    workout("2026-10-27", [["Barbell Squat", [[-3, 100], [5, -20], ["x", 50], [2, 50]]]]),
    { payload: null, logged_at: null },
  ];
  const v = computeVolume(sessions, bodyPartOf, 7, "2026-10-27");
  expect(v.total_volume).toBe(100); // only 2 x 50; -20 lb counts as 0
  expect(v.sets).toBe(2);
});
