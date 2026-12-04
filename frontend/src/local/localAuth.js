/**
 * Email and password accounts for standalone builds, kept in this browser.
 *
 * It offers the same calls FITTMM makes on Firebase Auth (createUser…,
 * signIn…, onIdTokenChanged, updatePassword, …), so authService.js and the
 * pages work unchanged. Passwords are stored only as salted PBKDF2-SHA256
 * hashes. Methods that need a server (Google, Apple, phone codes, email links)
 * fail with "auth/operation-not-allowed".
 */
import {
  findAccountByEmail,
  getAccount,
  issueToken,
  nextAccountId,
  removeAccount,
  revokeToken,
  saveAccount,
} from "./localStore";

const SESSION_KEY = "fittmm.local.session";
export const PBKDF2_ITERATIONS = 600000;

class LocalAuthError extends Error {
  constructor(code, message) {
    super(message || code);
    this.code = code;
  }
}

const notAvailable = () => Promise.reject(new LocalAuthError("auth/operation-not-allowed"));

// ---------- Passwords ----------
function toHex(buffer) {
  return Array.from(new Uint8Array(buffer), (b) => b.toString(16).padStart(2, "0")).join("");
}

function fromHex(hex) {
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i += 1) out[i] = parseInt(hex.substr(i * 2, 2), 16);
  return out;
}

export async function hashPassword(password, saltHex, iterations = PBKDF2_ITERATIONS) {
  const salt = saltHex ? fromHex(saltHex) : crypto.getRandomValues(new Uint8Array(16));
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, [
    "deriveBits",
  ]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt, iterations }, key, 256);
  return { salt: toHex(salt), hash: toHex(bits), iterations };
}

function sameString(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function passwordMatches(account, password) {
  if (!account?.password) return false;
  const { salt, hash, iterations } = account.password;
  const attempt = await hashPassword(String(password || ""), salt, iterations);
  return sameString(attempt.hash, hash);
}

function checkPasswordRule(password) {
  if (!password || password.length < 8 || !/[A-Za-z]/.test(password) || !/\d/.test(password)) {
    throw new LocalAuthError("auth/weak-password");
  }
}

// ---------- Users ----------
function makeUser(account, token) {
  const user = {
    uid: account.uid,
    email: account.email,
    emailVerified: true,
    displayName: account.displayName || null,
    phoneNumber: null,
    providerData: [{ providerId: "password", uid: account.email, email: account.email }],
    metadata: {
      creationTime: new Date(account.createdAt).toUTCString(),
      lastSignInTime: account.lastSignInAt ? new Date(account.lastSignInAt).toUTCString() : undefined,
    },
    async getIdToken() {
      return token;
    },
    async getIdTokenResult() {
      return { token, claims: { email: account.email, email_verified: true } };
    },
    async reload() {
      const fresh = getAccount(account.uid);
      if (!fresh) throw new LocalAuthError("auth/user-not-found");
      user.displayName = fresh.displayName || null;
    },
    async delete() {
      removeAccount(account.uid);
      setSession(null);
    },
  };
  return user;
}

const listeners = new Set();
const auth = {
  currentUser: null,
  settings: {},
  useDeviceLanguage() {},
  async authStateReady() {},
};
let persistence = "local";

function readSession() {
  for (const store of [sessionStorage, localStorage]) {
    try {
      const raw = store.getItem(SESSION_KEY);
      if (raw) return JSON.parse(raw);
    } catch (_) {}
  }
  return null;
}

function setSession(session) {
  const previous = readSession();
  if (previous?.token && previous.token !== session?.token) revokeToken(previous.token);
  sessionStorage.removeItem(SESSION_KEY);
  localStorage.removeItem(SESSION_KEY);
  if (session) {
    const store = persistence === "session" ? sessionStorage : localStorage;
    store.setItem(SESSION_KEY, JSON.stringify(session));
  }
  restore();
}

function restore() {
  const session = readSession();
  const account = session ? getAccount(session.uid) : null;
  auth.currentUser = account ? makeUser(account, session.token) : null;
  listeners.forEach((cb) => cb(auth.currentUser));
}

function startSession(account) {
  const updated = saveAccount({ ...account, lastSignInAt: Date.now() });
  setSession({ uid: updated.uid, token: issueToken(updated.uid) });
  return auth.currentUser;
}

// Signing out in another tab signs out here too
if (typeof window !== "undefined") {
  window.addEventListener("storage", (e) => {
    if (e.key === SESSION_KEY || e.key === null) restore();
  });
}

// ---------- Firebase Auth-shaped API ----------
export const fb = {
  browserLocalPersistence: "local",
  browserSessionPersistence: "session",

  async setPersistence(_auth, value) {
    persistence = value === "session" ? "session" : "local";
  },

  onIdTokenChanged(_auth, callback) {
    listeners.add(callback);
    Promise.resolve().then(() => callback(auth.currentUser));
    return () => listeners.delete(callback);
  },

  async createUserWithEmailAndPassword(_auth, email, password) {
    const address = String(email || "").trim().toLowerCase();
    if (!address) throw new LocalAuthError("auth/missing-email");
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(address)) throw new LocalAuthError("auth/invalid-email");
    checkPasswordRule(password);
    if (findAccountByEmail(address)) throw new LocalAuthError("auth/email-already-in-use");
    const bytes = crypto.getRandomValues(new Uint8Array(12));
    const account = {
      uid: `u${toHex(bytes)}`,
      id: nextAccountId(),
      email: address,
      displayName: "",
      password: await hashPassword(password),
      createdAt: Date.now(),
    };
    saveAccount(account);
    const user = startSession(account);
    return { user, _isNewUser: true };
  },

  async signInWithEmailAndPassword(_auth, email, password) {
    const account = findAccountByEmail(email);
    if (!account || !(await passwordMatches(account, password))) {
      throw new LocalAuthError("auth/invalid-credential");
    }
    return { user: startSession(account), _isNewUser: false };
  },

  async signOut() {
    setSession(null);
  },

  async updateProfile(user, { displayName }) {
    const account = getAccount(user.uid);
    if (!account) throw new LocalAuthError("auth/user-not-found");
    saveAccount({ ...account, displayName: displayName || "" });
    user.displayName = displayName || null;
  },

  async sendEmailVerification() {
    // Standalone accounts don't need a verified email
  },

  getAdditionalUserInfo(cred) {
    return { isNewUser: Boolean(cred?._isNewUser) };
  },

  EmailAuthProvider: {
    credential(email, password) {
      return { email, password };
    },
  },

  async reauthenticateWithCredential(user, cred) {
    const account = getAccount(user.uid);
    if (!account || !(await passwordMatches(account, cred.password))) {
      throw new LocalAuthError("auth/invalid-credential");
    }
  },

  async updatePassword(user, newPassword) {
    checkPasswordRule(newPassword);
    const account = getAccount(user.uid);
    if (!account) throw new LocalAuthError("auth/user-not-found");
    saveAccount({ ...account, password: await hashPassword(newPassword) });
  },

  async getRedirectResult() {
    return null;
  },

  // Need Firebase or a server
  GoogleAuthProvider: class {
    setCustomParameters() {}
  },
  OAuthProvider: class {
    addScope() {}
  },
  signInWithPopup: notAvailable,
  signInWithRedirect: notAvailable,
  reauthenticateWithPopup: notAvailable,
  linkWithPopup: notAvailable,
  linkWithCredential: notAvailable,
  unlink: notAvailable,
  sendPasswordResetEmail: notAvailable,
  signInWithPhoneNumber: notAvailable,
  updatePhoneNumber: notAvailable,
  checkActionCode: notAvailable,
  applyActionCode: notAvailable,
  verifyPasswordResetCode: notAvailable,
  confirmPasswordReset: notAvailable,
};

restore();

/**
 * Removes an account and its data from this browser. Used when the password
 * is forgotten: there's no email or phone to reset it with. Anyone using this
 * browser could already clear its site data, so no password is asked.
 * Returns false if no account here uses that email.
 */
export function forgetAccount(email) {
  const account = findAccountByEmail(email);
  if (!account) return false;
  const signedInHere = auth.currentUser?.uid === account.uid;
  removeAccount(account.uid);
  if (signedInHere) setSession(null);
  return true;
}

export function getLocalAuth() {
  return { auth, fb };
}
