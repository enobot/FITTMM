/**
 * Helpers for the standalone tests, which run in Jest's Node environment:
 * Web Crypto, in-memory localStorage/sessionStorage, and fetch() serving the
 * real exercise library from backend/data.
 */
const fs = require("fs");
const path = require("path");
const { webcrypto } = require("crypto");

class MemoryStorage {
  constructor() {
    this.map = new Map();
  }
  get length() {
    return this.map.size;
  }
  key(i) {
    return [...this.map.keys()][i] ?? null;
  }
  getItem(k) {
    return this.map.has(k) ? this.map.get(k) : null;
  }
  setItem(k, v) {
    this.map.set(k, String(v));
  }
  removeItem(k) {
    this.map.delete(k);
  }
  clear() {
    this.map.clear();
  }
}

const LIBRARY_PATH = path.join(__dirname, "..", "..", "..", "backend", "data", "exercise_library.json");
let libraryText = null;

export function installBrowserStandIns() {
  if (!globalThis.crypto || !globalThis.crypto.subtle) {
    Object.defineProperty(globalThis, "crypto", { value: webcrypto, configurable: true });
  }
  globalThis.localStorage = new MemoryStorage();
  globalThis.sessionStorage = new MemoryStorage();
  globalThis.fetch = async (url) => {
    if (!String(url).endsWith("data/exercise-library.json")) throw new Error(`Unexpected fetch: ${url}`);
    libraryText = libraryText || fs.readFileSync(LIBRARY_PATH, "utf8");
    return { ok: true, json: async () => JSON.parse(libraryText) };
  };
}

export function resetStorage() {
  globalThis.localStorage.clear();
  globalThis.sessionStorage.clear();
}
