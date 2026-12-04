/**
 * The FITTMM API, answered from this browser's storage in standalone builds.
 *
 * Routes, request bodies, validation messages and response shapes follow the
 * FastAPI backend (backend/routers/*.py), so the pages can't tell the
 * difference. Each request must carry a token from localAuth; every account
 * only sees its own data.
 */
import {
  accountForToken,
  emptyData,
  nextCustomExerciseId,
  readData,
  removeData,
  writeData,
} from "./localStore";
import { computeVolume } from "./volume";
import {
  EVERYDAY_NAMES,
  exerciseOut,
  formTips,
  loadLibrary,
  normalizeQuery,
  tutorialQuery,
  youtubeSearchUrl,
} from "./exerciseLibrary";

const CUSTOM_ID_BASE = 100000;
const MAX_SESSIONS_RETURNED = 500;

class HttpError extends Error {
  constructor(status, detail) {
    super(typeof detail === "string" ? detail : "Request failed");
    this.status = status;
    this.detail = detail;
  }
}

const invalid = (msg) => new HttpError(422, [{ msg }]);

function json(status, body) {
  return new Response(body === undefined ? "" : JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

// ---------- Dates ----------
function todayString() {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function isDateString(v) {
  if (typeof v !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(v)) return false;
  const [y, m, d] = v.split("-").map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return dt.getUTCFullYear() === y && dt.getUTCMonth() === m - 1 && dt.getUTCDate() === d;
}

function ageOn(birthday, today = todayString()) {
  if (!isDateString(birthday)) return null;
  const [by, bm, bd] = birthday.split("-").map(Number);
  if (by <= 1900) return null;
  const [ty, tm, td] = today.split("-").map(Number);
  return ty - by - (tm < bm || (tm === bm && td < bd) ? 1 : 0);
}

// ---------- Profile ----------
function bmiFor(weight, height) {
  if (!weight || !height) return null;
  return Math.round(((703 * weight) / height ** 2) * 10) / 10;
}

function bmiCategory(bmi) {
  if (bmi == null) return null;
  if (bmi < 18.5) return "Underweight";
  if (bmi < 25) return "Healthy weight";
  if (bmi < 30) return "Overweight";
  return "Obesity";
}

function weightsNewestFirst(data) {
  return [...data.weights].sort((a, b) =>
    a.recorded_on === b.recorded_on ? b.id - a.id : a.recorded_on < b.recorded_on ? 1 : -1
  );
}

function currentWeight(data) {
  return weightsNewestFirst(data)[0]?.weight ?? null;
}

function profileOut(account, data) {
  const p = data.profile;
  const entries = weightsNewestFirst(data);
  const weight = entries[0]?.weight ?? null;
  const age = ageOn(p.date_of_birth);
  const bmi = bmiFor(weight, p.height);
  return {
    id: account.id,
    email: account.email,
    fname: p.fname || "",
    lname: p.lname || "",
    date_of_birth: age != null ? p.date_of_birth : null,
    age,
    gender: p.gender ?? null,
    height: p.height ?? null,
    weight,
    previous_weight: entries[1]?.weight ?? null,
    goal_weight: p.goal_weight ?? null,
    unit_system: p.unit_system || "imperial",
    bmi,
    bmi_category: bmiCategory(bmi),
    profile_complete: Boolean(p.fname && age != null && p.height && weight),
  };
}

function numberInRange(value, field, min, max) {
  if (value === null) return null;
  const n = typeof value === "string" && value.trim() !== "" ? Number(value) : value;
  if (typeof n !== "number" || !Number.isFinite(n)) throw invalid(`${field} must be a number`);
  if (n < min) throw invalid(`Input should be greater than or equal to ${min}`);
  if (n > max) throw invalid(`Input should be less than or equal to ${max}`);
  return n;
}

function text(value, max) {
  if (value === null) return null;
  if (typeof value !== "string") throw invalid("Input should be a valid string");
  const s = value.trim();
  if (s.length > max) throw invalid(`String should have at most ${max} characters`);
  return s;
}

function checkBirthday(value) {
  if (value === null) return null;
  if (!isDateString(value)) throw invalid("Input should be a valid date");
  const today = todayString();
  if (value > today) throw invalid("Birthday can't be in the future");
  if (Number(value.slice(0, 4)) < 1900) throw invalid("Birthday must be after 1900");
  if (ageOn(value, today) < 13) throw invalid("You must be at least 13 to use FITTMM");
  return value;
}

function addOrReplaceTodaysWeight(data, weight) {
  const today = todayString();
  const existing = data.weights.find((w) => w.recorded_on === today);
  if (existing) existing.weight = weight;
  else data.weights.push({ id: data.nextId++, weight, recorded_on: today });
}

function updateProfile(account, data, body) {
  const changes = body && typeof body === "object" ? body : {};
  const p = { ...data.profile };
  if ("fname" in changes) p.fname = text(changes.fname, 50) ?? "";
  if ("lname" in changes) p.lname = text(changes.lname, 50) ?? "";
  if ("gender" in changes) p.gender = text(changes.gender, 50);
  if ("date_of_birth" in changes) p.date_of_birth = checkBirthday(changes.date_of_birth);
  if ("height" in changes) p.height = numberInRange(changes.height, "height", 20, 108);
  if ("goal_weight" in changes) p.goal_weight = numberInRange(changes.goal_weight, "goal_weight", 20, 1000);
  if ("unit_system" in changes) {
    if (!["imperial", "metric"].includes(changes.unit_system)) {
      throw invalid("String should match pattern '^(imperial|metric)$'");
    }
    p.unit_system = changes.unit_system;
  }
  const newWeight = "weight" in changes ? numberInRange(changes.weight, "weight", 20, 1000) : null;
  data.profile = p;
  // A new weight from the profile form is today's weigh-in
  if (newWeight != null && newWeight !== currentWeight(data)) addOrReplaceTodaysWeight(data, newWeight);
  return profileOut(account, data);
}

// ---------- Exercises ----------
function customId() {
  return nextCustomExerciseId(CUSTOM_ID_BASE);
}

async function visibleExercises(data) {
  const library = await loadLibrary();
  return [...library, ...data.exercises];
}

async function visibleExercise(data, id) {
  const ex = (await visibleExercises(data)).find((e) => e.id === id);
  if (!ex) throw new HttpError(404, "Exercise not found");
  return ex;
}

function findByName(list, name) {
  const key = String(name).trim().toLowerCase();
  // Library entry first, like the API
  return (
    list.find((e) => e.userid == null && e.name.toLowerCase() === key) ||
    list.find((e) => e.name.toLowerCase() === key) ||
    null
  );
}

async function listExercises(data, params) {
  let list = await visibleExercises(data);
  const q = (params.get("q") || "").trim().toLowerCase();
  if (q) list = list.filter((e) => e.name.toLowerCase().includes(q));
  for (const field of ["body_part", "equipment", "level", "category"]) {
    const v = (params.get(field) || "").trim().toLowerCase();
    if (v) list = list.filter((e) => e[field] === v);
  }
  return [...list]
    .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()))
    .map(exerciseOut);
}

async function createExercise(data, account, body) {
  const name = String(body?.name ?? "").trim();
  if (!name || name.length > 100) throw new HttpError(400, "Exercise name must be 1 to 100 characters");
  if (findByName(await visibleExercises(data), name)) {
    throw new HttpError(400, `Exercise with name '${body.name}' already exists`);
  }
  let bodyPart = body?.body_part;
  bodyPart = typeof bodyPart === "string" ? bodyPart.trim().toLowerCase() || null : null;
  if (bodyPart && bodyPart.length > 50) throw invalid("String should have at most 50 characters");
  const ex = {
    id: customId(),
    name,
    userid: account.id,
    description: body?.description || "",
    image: body?.image || "",
    body_part: bodyPart,
  };
  data.exercises.push(ex);
  return exerciseOut(ex);
}

async function exerciseDetail(data, id) {
  const ex = await visibleExercise(data, id);
  return {
    ...exerciseOut(ex),
    force: ex.force ?? null,
    mechanic: ex.mechanic ?? null,
    secondary_muscles: ex.secondary_muscles || [],
    instructions: ex.instructions || [],
    tips: formTips(ex),
    video_query: tutorialQuery(ex.name),
  };
}

// Video search needs a server-side YouTube key, so offer a plain search link
function videoSearch(q) {
  const query = normalizeQuery(q);
  return { configured: false, query, videos: [], search_url: youtubeSearchUrl(query), error: null };
}

// ---------- Plan ----------
async function savePlan(data, body) {
  if (!body || typeof body.name !== "string" || !Array.isArray(body.workouts)) {
    throw invalid("Plan needs a name and a list of workouts");
  }
  const all = await visibleExercises(data);
  const byId = new Map(all.map((e) => [e.id, e]));
  const plan = { id: data.nextId++, name: body.name, description: body.description || "", workouts: [] };
  for (const wo of body.workouts) {
    const workout = { id: data.nextId++, name: wo.name || "", description: wo.description || "", workout_exercises: [] };
    for (const we of wo.workout_exercises || []) {
      const ex = byId.get(we.exerciseid);
      if (!ex) throw new HttpError(404, `Exercise ${we.exerciseid} not found`);
      if (!Number.isInteger(we.day_of_week) || we.day_of_week < 0 || we.day_of_week > 6) {
        throw new HttpError(400, `${we.day_of_week} is not a valid day of the week`);
      }
      workout.workout_exercises.push({
        id: data.nextId++,
        workoutid: workout.id,
        exerciseid: we.exerciseid,
        sets: null,
        reps: null,
        weight: null,
        duration: null,
        day_of_week: we.day_of_week,
        name: ex.name,
      });
    }
    plan.workouts.push(workout);
  }
  data.plan = plan;
  return plan;
}

// ---------- Volume ----------
async function volume(data, params) {
  const daysRaw = params.get("days");
  const days = daysRaw == null ? 30 : Number(daysRaw);
  if (!Number.isInteger(days) || days < 1 || days > 365) throw invalid("days must be between 1 and 365");
  const tzOffset = Number(params.get("tz_offset") || 0);
  if (!Number.isInteger(tzOffset) || tzOffset < -840 || tzOffset > 840) {
    throw invalid("tz_offset must be between -840 and 840");
  }
  const today = params.get("today");
  if (today != null && !isDateString(today)) throw invalid("Input should be a valid date");
  const all = await visibleExercises(data);
  const parts = new Map();
  const bodyPartOf = (name) => {
    const key = name.toLowerCase();
    if (!parts.has(key)) {
      let ex = findByName(all, name);
      if (!ex?.body_part && EVERYDAY_NAMES[key]) ex = findByName(all, EVERYDAY_NAMES[key]);
      parts.set(key, ex?.body_part || null);
    }
    return parts.get(key);
  };
  return computeVolume(data.sessions, bodyPartOf, days, today || todayString(), tzOffset);
}

// ---------- Router ----------
async function route(method, path, params, body, account) {
  const data = readData(account.id);
  let save = false;
  let out;
  let m;

  if (path === "/auth/me" && method === "GET") {
    out = { id: account.id, email: account.email, fname: data.profile.fname || "", lname: data.profile.lname || "" };
  } else if (path === "/auth/me/data" && method === "DELETE") {
    // Like the API: keep the name and units, remove everything else
    const fresh = emptyData();
    fresh.profile = {
      ...fresh.profile,
      fname: data.profile.fname,
      lname: data.profile.lname,
      unit_system: data.profile.unit_system,
    };
    writeData(account.id, fresh);
    return { ok: true };
  } else if (path === "/auth/me" && method === "DELETE") {
    removeData(account.id);
    return { ok: true };
  } else if (path === "/profile" && method === "GET") {
    out = profileOut(account, data);
  } else if (path === "/profile" && method === "PATCH") {
    out = updateProfile(account, data, body);
    save = true;
  } else if (path === "/profile/weights" && method === "GET") {
    out = weightsNewestFirst(data);
  } else if (path === "/profile/weights" && method === "POST") {
    const weight = numberInRange(body?.weight ?? null, "weight", 20, 1000);
    if (weight == null) throw invalid("Field required");
    let recordedOn = body?.recorded_on ?? null;
    if (recordedOn != null) {
      if (!isDateString(recordedOn)) throw invalid("Input should be a valid date");
      if (recordedOn > todayString()) throw invalid("Date can't be in the future");
    }
    out = { id: data.nextId++, weight, recorded_on: recordedOn || todayString() };
    data.weights.push(out);
    save = true;
  } else if ((m = /^\/profile\/weights\/(\d+)$/.exec(path)) && method === "DELETE") {
    const id = Number(m[1]);
    if (!data.weights.some((w) => w.id === id)) throw new HttpError(404, "Weight entry not found");
    data.weights = data.weights.filter((w) => w.id !== id);
    out = { ok: true };
    save = true;
  } else if (path === "/workout/exercises" && method === "GET") {
    out = await listExercises(data, params);
  } else if (path === "/workout/exercises" && method === "POST") {
    out = await createExercise(data, account, body);
    save = true;
  } else if ((m = /^\/workout\/exercises\/(\d+)$/.exec(path)) && method === "GET") {
    out = await exerciseDetail(data, Number(m[1]));
  } else if ((m = /^\/workout\/exercises\/(\d+)\/videos$/.exec(path)) && method === "GET") {
    const ex = await visibleExercise(data, Number(m[1]));
    out = videoSearch(tutorialQuery(ex.name));
  } else if (path === "/workout/videos" && method === "GET") {
    const q = params.get("q") || "";
    if (q.length < 2 || q.length > 150) throw invalid("q must be 2 to 150 characters");
    out = videoSearch(q);
  } else if (path === "/workout/plan" && method === "GET") {
    if (!data.plan) throw new HttpError(404, "Plan not found");
    out = data.plan;
  } else if ((path === "/workout/plan" && method === "PUT") || (path === "/workout/plans" && method === "POST")) {
    out = await savePlan(data, body);
    save = true;
  } else if (path === "/workout/sessions" && method === "GET") {
    out = [...data.sessions]
      .sort((a, b) => (a.logged_at < b.logged_at ? 1 : a.logged_at > b.logged_at ? -1 : b.id - a.id))
      .slice(0, MAX_SESSIONS_RETURNED);
  } else if (path === "/workout/sessions" && method === "POST") {
    if (!body || typeof body.payload !== "object" || body.payload === null || Array.isArray(body.payload)) {
      throw invalid("payload must be an object");
    }
    out = { id: data.nextId++, logged_at: new Date().toISOString().replace(/Z$/, ""), payload: body.payload };
    data.sessions.push(out);
    save = true;
  } else if (path === "/workout/volume" && method === "GET") {
    out = await volume(data, params);
  } else {
    throw new HttpError(404, "Not Found");
  }

  if (save) writeData(account.id, data);
  return out;
}

function bmi(body) {
  const weight = Number(body?.weight);
  const height = Number(body?.height);
  if (!Number.isFinite(weight) || !Number.isFinite(height) || height === 0) {
    throw invalid("weight and height must be numbers");
  }
  return { bmi: Math.round((weight / height ** 2) * 100) / 100 };
}

function authorizationHeader(headers) {
  if (!headers) return "";
  if (typeof headers.get === "function") return headers.get("Authorization") || "";
  const key = Object.keys(headers).find((k) => k.toLowerCase() === "authorization");
  return key ? String(headers[key]) : "";
}

/**
 * Answers one API request. Returns { status, data } where data is the JSON
 * body the FastAPI backend would send.
 */
export async function localRequest(url, { method = "GET", headers, body } = {}) {
  const verb = String(method).toUpperCase();
  const parsed = new URL(url, "http://fittmm.local");
  const path = parsed.pathname.replace(/\/+$/, "") || "/";
  let input;
  try {
    input = body ? JSON.parse(body) : undefined;
  } catch (_) {
    return { status: 422, data: { detail: [{ msg: "Request body isn't valid JSON" }] } };
  }

  try {
    if (path === "/api/calculate-bmi" && verb === "POST") return { status: 200, data: bmi(input) };

    const token = authorizationHeader(headers).replace(/^Bearer\s+/i, "");
    const account = accountForToken(token);
    if (!account) return { status: 401, data: { detail: "Could not validate credentials" } };

    return { status: 200, data: await route(verb, path, parsed.searchParams, input, account) };
  } catch (err) {
    if (err instanceof HttpError) return { status: err.status, data: { detail: err.detail } };
    return { status: 500, data: { detail: err?.message || "Something went wrong." } };
  }
}

/** fetch()-style entry point used by api/backendFetch.js. */
export async function handleLocalRequest(url, options = {}) {
  const { status, data } = await localRequest(url, options);
  return json(status, data);
}
