import { PLAN_DAY_ORDER } from "./days";

const FIELDS = ["sets", "reps", "reps_max", "rest_seconds", "progression"];
// The same limits the API enforces
const LIMITS = { sets: [1, 20], reps: [1, 100], reps_max: [1, 100], rest_seconds: [0, 600] };

/** Turns whatever is in the inputs into values the API will accept. */
export function cleanTarget(target = {}) {
  const out = {};
  Object.entries(LIMITS).forEach(([key, [min, max]]) => {
    const raw = target[key];
    const n = Math.round(Number(raw));
    out[key] = raw === "" || raw == null || Number.isNaN(n) ? null : Math.min(max, Math.max(min, n));
  });
  if (out.reps != null && out.reps_max != null && out.reps_max < out.reps) out.reps_max = out.reps;
  out.progression = String(target.progression || "").trim().slice(0, 250) || null;
  return out;
}

/** { Monday: { "Exercise name": target } } for the rows that have one. */
export function targetsFromApiPlan(plan) {
  const out = {};
  (plan?.workouts || []).forEach((workout) => {
    (workout.workout_exercises || []).forEach((row) => {
      const day = PLAN_DAY_ORDER[row.day_of_week];
      if (!day || !row.name || FIELDS.every((f) => row[f] == null)) return;
      out[day] = out[day] || {};
      out[day][row.name] = Object.fromEntries(FIELDS.map((f) => [f, row[f] ?? null]));
    });
  });
  return out;
}

export function formatRest(seconds) {
  if (seconds == null || seconds === "") return "";
  const n = Number(seconds);
  return n >= 120 && n % 60 === 0 ? `${n / 60} min` : `${n} s`;
}

/** "4 × 8–12 · rest 2 min" */
export function formatTarget(target) {
  if (!target) return "";
  const { sets, reps, reps_max, rest_seconds } = target;
  const range = reps && reps_max && Number(reps_max) !== Number(reps) ? `${reps}–${reps_max}` : reps || "";
  const work = sets && range ? `${sets} × ${range}` : sets ? `${sets} sets` : range ? `${range} reps` : "";
  const rest = formatRest(rest_seconds);
  return [work, rest && `rest ${rest}`].filter(Boolean).join(" · ");
}
