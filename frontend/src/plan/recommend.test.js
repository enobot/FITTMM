import fs from "fs";
import path from "path";
import { MUSCLES, POOL, SPLITS, recommendPlan, swapExercise, weeklySets } from "./recommend";

const library = JSON.parse(
  fs.readFileSync(path.resolve(__dirname, "../../../backend/data/exercise_library.json"), "utf8")
);
const libraryNames = new Set((library.exercises || library).map((e) => e.name));

const allItems = (plan) => plan.days.flatMap((d) => d.exercises);

const everyChoice = () => {
  const out = [];
  ["growth", "strength"].forEach((goal) =>
    Object.entries(SPLITS).forEach(([split, s]) =>
      s.days.forEach((days) =>
        [[], ["glutes", "chest"], ["quads", "hamstrings", "glutes"], ["biceps"]].forEach((focus) =>
          out.push({ goal, split, days, focus })
        )
      )
    )
  );
  return out;
};

test("every suggested exercise is in the exercise library", () => {
  MUSCLES.forEach((m) => POOL[m.id].forEach((e) => expect(libraryNames).toContain(e.name)));
});

test("every choice gives the asked number of days with sensible targets", () => {
  everyChoice().forEach((choice) => {
    const plan = recommendPlan(choice);
    expect(plan.days).toHaveLength(choice.days);
    expect(new Set(plan.days.map((d) => d.day)).size).toBe(choice.days);
    plan.days.forEach((d) => {
      expect(d.exercises.length).toBeGreaterThan(0);
      // The schedule stores one row per exercise name per day
      expect(new Set(d.exercises.map((e) => e.name)).size).toBe(d.exercises.length);
      d.exercises.forEach((e) => {
        expect(e.sets).toBeGreaterThanOrEqual(2);
        expect(e.sets).toBeLessThanOrEqual(4);
        expect(e.reps).toBeLessThan(e.reps_max);
        expect(e.rest_seconds).toBeGreaterThanOrEqual(90);
        expect(e.progression.length).toBeLessThanOrEqual(250);
      });
    });
  });
});

test("a growth plan gives each focus muscle at least 10 weekly sets", () => {
  everyChoice()
    .filter((c) => c.goal === "growth")
    .forEach((choice) => {
      const sets = weeklySets(recommendPlan(choice).days);
      choice.focus.forEach((m) => expect(sets[m]).toBeGreaterThanOrEqual(10));
    });
});

test("a strength plan uses heavy low-rep sets with long rest on compound lifts", () => {
  const plan = recommendPlan({ goal: "strength", split: "full", days: 3, focus: ["chest"] });
  const bench = allItems(plan).find((e) => e.muscle === "chest" && e.compound);
  expect(bench).toMatchObject({ reps: 4, reps_max: 6, rest_seconds: 180, sets: 3 });
});

test("focus exercises come first in the session", () => {
  const plan = recommendPlan({ goal: "growth", split: "full", days: 3, focus: ["glutes"] });
  plan.days.forEach((d) => expect(d.exercises[0].muscle).toBe("glutes"));
});

test("upper/lower on 3 days gives the focused half two of them", () => {
  const plan = recommendPlan({ goal: "growth", split: "upperLower", days: 3, focus: ["glutes"] });
  expect(plan.days.map((d) => d.title)).toEqual(["Lower", "Upper", "Lower"]);
});

test("says so when a split trains a focus muscle only once a week", () => {
  const plan = recommendPlan({ goal: "strength", split: "ppl", days: 3, focus: ["chest"] });
  expect(plan.notes.join(" ")).toMatch(/once a week/i);
});

test("an impossible split and day count is refused", () => {
  expect(() => recommendPlan({ goal: "growth", split: "ppl", days: 2, focus: [] })).toThrow();
});

test("swapping to a different kind of exercise updates the reps and rest", () => {
  const thrust = { muscle: "glutes", name: "Barbell Hip Thrust", compound: true, sets: 4, reps: 6, reps_max: 10, rest_seconds: 120 };
  expect(swapExercise("growth", thrust, "Pull Through")).toMatchObject({
    name: "Pull Through",
    compound: false,
    sets: 4,
    reps: 10,
    reps_max: 15,
    rest_seconds: 90,
  });
  // Same kind of exercise: keep whatever the person typed
  expect(swapExercise("growth", { ...thrust, reps: 7 }, "Barbell Step Ups")).toMatchObject({ reps: 7, compound: true });
});
