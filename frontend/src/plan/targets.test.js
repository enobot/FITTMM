import { cleanTarget, formatTarget, targetsFromApiPlan } from "./targets";

test("reads targets by day and exercise name", () => {
  const plan = {
    workouts: [
      {
        workout_exercises: [
          { name: "Barbell Squat", day_of_week: 1, sets: 4, reps: 8, reps_max: 12, rest_seconds: 120, progression: "Add weight." },
          { name: "Crunches", day_of_week: 1, sets: null, reps: null },
        ],
      },
    ],
  };
  expect(targetsFromApiPlan(plan)).toEqual({
    Monday: {
      "Barbell Squat": { sets: 4, reps: 8, reps_max: 12, rest_seconds: 120, progression: "Add weight." },
    },
  });
});

test("keeps typed values inside what the API accepts", () => {
  expect(cleanTarget({ sets: "99", reps: "12", reps_max: "8", rest_seconds: "", progression: " " })).toEqual({
    sets: 20,
    reps: 12,
    reps_max: 12,
    rest_seconds: null,
    progression: null,
  });
});

test("formats a target for reading", () => {
  expect(formatTarget({ sets: 4, reps: 8, reps_max: 12, rest_seconds: 120 })).toBe("4 × 8–12 · rest 2 min");
  expect(formatTarget({ sets: 3, reps: 5, rest_seconds: 90 })).toBe("3 × 5 · rest 90 s");
  expect(formatTarget(undefined)).toBe("");
});
