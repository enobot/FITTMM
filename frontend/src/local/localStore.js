/**
 * Storage for standalone builds: accounts, sign-in tokens and each account's
 * training data, kept as JSON in this browser's localStorage.
 *
 * Keys:
 *   fittmm.local.accounts   { [uid]: account }
 *   fittmm.local.tokens     { [token]: uid }  (sessions that are signed in)
 *   fittmm.local.nextId     next numeric account id
 *   fittmm.local.data.<id>  one account's profile, plan, workouts and weigh-ins
 */
const PREFIX = "fittmm.local.";
const ACCOUNTS = `${PREFIX}accounts`;
const TOKENS = `${PREFIX}tokens`;
const NEXT_ID = `${PREFIX}nextId`;
const NEXT_EXERCISE_ID = `${PREFIX}nextExerciseId`;
const MAX_TOKENS_PER_ACCOUNT = 10;

function readJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch (_) {
    return fallback;
  }
}

function writeJson(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch (err) {
    const full = err && (err.name === "QuotaExceededError" || err.code === 22);
    throw new Error(
      full
        ? "This browser's storage for FITTMM is full. Remove old workouts or data in Settings, then try again."
        : "Couldn't save to this browser's storage."
    );
  }
}

// ---------- Accounts ----------
export function listAccounts() {
  return readJson(ACCOUNTS, {});
}

export function getAccount(uid) {
  return listAccounts()[uid] || null;
}

export function findAccountByEmail(email) {
  const key = String(email || "").trim().toLowerCase();
  return Object.values(listAccounts()).find((a) => a.email === key) || null;
}

export function saveAccount(account) {
  const all = listAccounts();
  all[account.uid] = account;
  writeJson(ACCOUNTS, all);
  return account;
}

export function removeAccount(uid) {
  const all = listAccounts();
  const account = all[uid];
  delete all[uid];
  writeJson(ACCOUNTS, all);
  const tokens = readJson(TOKENS, {});
  Object.keys(tokens).forEach((t) => {
    if (tokens[t] === uid) delete tokens[t];
  });
  writeJson(TOKENS, tokens);
  if (account) localStorage.removeItem(dataKey(account.id));
}

export function nextAccountId() {
  const n = Number(localStorage.getItem(NEXT_ID)) || 1;
  localStorage.setItem(NEXT_ID, String(n + 1));
  return n;
}

/** Custom exercise ids are unique across every account in this browser, like the API's. */
export function nextCustomExerciseId(base) {
  const n = Math.max(Number(localStorage.getItem(NEXT_EXERCISE_ID)) || 0, base) + 1;
  localStorage.setItem(NEXT_EXERCISE_ID, String(n));
  return n;
}

// ---------- Sign-in tokens ----------
export function issueToken(uid) {
  const bytes = new Uint8Array(24);
  crypto.getRandomValues(bytes);
  const token = `local.${Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("")}`;
  const tokens = readJson(TOKENS, {});
  tokens[token] = uid;
  // Keep only the newest few sessions per account (tabs closed without signing out)
  const mine = Object.keys(tokens).filter((t) => tokens[t] === uid);
  mine.slice(0, Math.max(0, mine.length - MAX_TOKENS_PER_ACCOUNT)).forEach((t) => delete tokens[t]);
  writeJson(TOKENS, tokens);
  return token;
}

export function revokeToken(token) {
  const tokens = readJson(TOKENS, {});
  if (token in tokens) {
    delete tokens[token];
    writeJson(TOKENS, tokens);
  }
}

/** The account a token belongs to, or null if it was signed out or never issued. */
export function accountForToken(token) {
  if (!token) return null;
  const uid = readJson(TOKENS, {})[token];
  return uid ? getAccount(uid) : null;
}

// ---------- Training data ----------
function dataKey(id) {
  return `${PREFIX}data.${id}`;
}

export function emptyData() {
  return {
    profile: {
      fname: "",
      lname: "",
      date_of_birth: null,
      gender: null,
      height: null,
      goal_weight: null,
      unit_system: "imperial",
    },
    weights: [],
    plan: null,
    sessions: [],
    exercises: [],
    nextId: 1,
  };
}

export function readData(id) {
  return { ...emptyData(), ...readJson(dataKey(id), {}) };
}

export function writeData(id, data) {
  writeJson(dataKey(id), data);
}

export function removeData(id) {
  localStorage.removeItem(dataKey(id));
}
