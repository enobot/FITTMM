/**
 * Training volume (reps x weight, in pounds) from logged workout sessions.
 * A JavaScript copy of backend/core/volume.py so standalone builds report the
 * same numbers as the API. Dates are "YYYY-MM-DD" strings in the user's own
 * calendar; weeks start on Sunday, matching the weekly plan.
 */

function number(value) {
  const n = Number(value);
  return Number.isFinite(n) && n >= 0 ? n : 0;
}

const round1 = (n) => Math.round(n * 10) / 10;

function parseDay(iso) {
  const [y, m, d] = iso.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d));
}

export function dayString(date) {
  return date.toISOString().slice(0, 10);
}

export function addDays(iso, days) {
  const d = parseDay(iso);
  d.setUTCDate(d.getUTCDate() + days);
  return dayString(d);
}

export function weekStart(iso) {
  return addDays(iso, -parseDay(iso).getUTCDay());
}

export function estimated1rm(weight, reps) {
  if (weight <= 0 || reps <= 0) return 0;
  if (reps === 1) return weight;
  return weight * (1 + reps / 30); // Epley
}

// Like the API, a date-time without a zone is read as UTC
function asUtc(value) {
  const s = String(value);
  return new Date(/T\d{2}:\d{2}(:\d{2}(\.\d+)?)?$/.test(s) ? `${s}Z` : s);
}

/** The calendar day a session happened on, or null. tzOffset is getTimezoneOffset() minutes. */
export function sessionDate(payload, loggedAt, tzOffset = 0) {
  const local = payload?.local_date;
  if (typeof local === "string" && /^\d{4}-\d{2}-\d{2}/.test(local)) return local.slice(0, 10);
  let when = typeof payload?.date === "string" ? asUtc(payload.date) : null;
  if (!when || Number.isNaN(when.getTime())) when = loggedAt ? asUtc(loggedAt) : null;
  if (!when || Number.isNaN(when.getTime())) return null;
  return dayString(new Date(when.getTime() - tzOffset * 60000));
}

/**
 * sessions: [{ payload, logged_at }]; bodyPartOf(name) -> body part or null.
 * Returns the same shape as GET /workout/volume.
 */
export function computeVolume(sessions, bodyPartOf, days, today, tzOffset = 0) {
  const start = addDays(today, -(days - 1));
  const thisWeekStart = weekStart(today);
  const lastWeekStart = addDays(thisWeekStart, -7);

  const daily = new Map();
  const weeklyVolume = new Map();
  const weeklyWorkouts = new Map();
  const byExercise = new Map();
  const byPart = new Map();
  const totals = { volume: 0, workouts: 0, sets: 0, reps: 0 };
  let thisWeek = 0;
  let lastWeek = 0;
  const add = (map, key, n) => map.set(key, (map.get(key) || 0) + n);

  for (const { payload, logged_at: loggedAt } of sessions) {
    if (!payload || typeof payload !== "object") continue;
    const d = sessionDate(payload, loggedAt, tzOffset);
    if (!d || d > today) continue;

    let sessionVolume = 0;
    const rows = [];
    for (const ex of Array.isArray(payload.exercises) ? payload.exercises : []) {
      if (!ex || typeof ex !== "object") continue;
      const name = String(ex.name || ex.exercise || "Workout").trim() || "Workout";
      for (const row of Array.isArray(ex.sets) ? ex.sets : []) {
        if (!row || typeof row !== "object") continue;
        const reps = Math.trunc(number(row.reps));
        const weight = number(row.weightLbs !== undefined ? row.weightLbs : row.weight);
        if (reps <= 0) continue;
        rows.push([name, reps, weight]);
        sessionVolume += reps * weight;
      }
    }
    if (!rows.length) continue;

    if (d >= thisWeekStart) thisWeek += sessionVolume;
    else if (d >= lastWeekStart) lastWeek += sessionVolume;

    if (d < start) continue;

    totals.workouts += 1;
    totals.volume += sessionVolume;
    add(daily, d, sessionVolume);
    add(weeklyVolume, weekStart(d), sessionVolume);
    add(weeklyWorkouts, weekStart(d), 1);

    for (const [name, reps, weight] of rows) {
      totals.sets += 1;
      totals.reps += reps;
      const key = name.toLowerCase();
      let stats = byExercise.get(key);
      if (!stats) {
        stats = {
          name,
          body_part: bodyPartOf(name),
          volume: 0,
          sets: 0,
          reps: 0,
          best_weight: 0,
          best_set_reps: 0,
          estimated_1rm: 0,
        };
        byExercise.set(key, stats);
      }
      stats.volume += reps * weight;
      stats.sets += 1;
      stats.reps += reps;
      if (weight > stats.best_weight || (weight === stats.best_weight && reps > stats.best_set_reps)) {
        stats.best_weight = weight;
        stats.best_set_reps = reps;
      }
      stats.estimated_1rm = Math.max(stats.estimated_1rm, estimated1rm(weight, reps));
      const part = stats.body_part || "other";
      const p = byPart.get(part) || { volume: 0, sets: 0 };
      p.volume += reps * weight;
      p.sets += 1;
      byPart.set(part, p);
    }
  }

  const weekly = [];
  for (let w = weekStart(start); w <= thisWeekStart; w = addDays(w, 7)) {
    weekly.push({ week_start: w, volume: round1(weeklyVolume.get(w) || 0), workouts: weeklyWorkouts.get(w) || 0 });
  }

  return {
    days,
    total_volume: round1(totals.volume),
    workouts: totals.workouts,
    sets: totals.sets,
    reps: totals.reps,
    this_week: round1(thisWeek),
    last_week: round1(lastWeek),
    daily: Array.from({ length: days }, (_, i) => {
      const date = addDays(start, i);
      return { date, volume: round1(daily.get(date) || 0) };
    }),
    weekly,
    by_exercise: [...byExercise.values()]
      .map((s) => ({ ...s, volume: round1(s.volume), estimated_1rm: round1(s.estimated_1rm) }))
      .sort((a, b) => b.volume - a.volume),
    by_body_part: [...byPart.entries()]
      .map(([body_part, v]) => ({ body_part, volume: round1(v.volume), sets: v.sets }))
      .sort((a, b) => b.volume - a.volume),
  };
}
