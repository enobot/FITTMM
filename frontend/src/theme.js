// One store for how the site looks. Pages read it through useTheme(), and it is
// the only code that touches the theme on <html>.
import { useSyncExternalStore } from "react";
import { canApply } from "./appearance/contrast";
import { DEFAULT_ID, emptyDocument, parseDocument, setMode as setDocumentMode } from "./appearance/document";
import { deriveTokens } from "./appearance/palette";
import { PRESETS } from "./appearance/presets";
import { appearanceKey, getStoredUser } from "./utils/fittmmStorage";

const MODE_KEY = "fittmm_theme"; // "light" or "dark"; no value means follow the system

const listeners = new Set();
let userId = null;
let record = null; // {document, revision, syncedAt, dirty} for the signed-in account
let deviceMode = "system";
let saveFailed = false;
let appliedNames = [];
let media = null;
let snapshot = null;

function readDeviceMode() {
    try {
        const stored = localStorage.getItem(MODE_KEY);
        return stored === "dark" || stored === "light" ? stored : "system";
    } catch {
        return "system";
    }
}

export function readRecord(id) {
    const fresh = { document: emptyDocument(deviceMode), revision: 0, syncedAt: null, dirty: false };
    let stored;
    try {
        stored = JSON.parse(localStorage.getItem(appearanceKey(id)));
    } catch {
        return fresh;
    }
    if (!stored) return fresh;
    const { status, document } = parseDocument(stored.document);
    // A newer version of the site wrote this, so I must not overwrite it
    if (status === "newer") return { ...fresh, readOnly: true };
    if (status !== "ok") return fresh;
    return {
        document,
        revision: Number.isInteger(stored.revision) ? stored.revision : 0,
        syncedAt: typeof stored.syncedAt === "string" ? stored.syncedAt : null,
        dirty: Boolean(stored.dirty),
    };
}

function persist() {
    if (record?.readOnly) return;
    const mode = record ? record.document.mode : deviceMode;
    try {
        if (mode === "system") localStorage.removeItem(MODE_KEY);
        else localStorage.setItem(MODE_KEY, mode);
        if (record) localStorage.setItem(appearanceKey(userId), JSON.stringify(record));
        saveFailed = false;
    } catch {
        saveFailed = true;
    }
}

function activePalette(doc) {
    if (doc.activePaletteId === DEFAULT_ID) return null;
    const chosen = [...PRESETS, ...doc.palettes].find((p) => p.id === doc.activePaletteId);
    // A synced copy never went past the Apply button, so I check it here too
    return chosen && canApply(chosen) ? chosen : null;
}

/** Puts the current choice on the page, then tells every component that reads it. */
function publish() {
    const root = window.document.documentElement;
    const doc = record ? record.document : emptyDocument(deviceMode);
    const theme = doc.mode === "system" ? (media?.matches ? "dark" : "light") : doc.mode;
    const palette = activePalette(doc);
    const tokens = palette ? deriveTokens(palette[theme]) : {};

    root.dataset.theme = theme;
    appliedNames.forEach((name) => root.style.removeProperty(name));
    Object.entries(tokens).forEach(([name, value]) => root.style.setProperty(name, value));
    appliedNames = Object.keys(tokens);
    if (palette) root.dataset.palette = "custom";
    else delete root.dataset.palette;

    snapshot = {
        theme,
        isDark: theme === "dark",
        mode: doc.mode,
        document: doc,
        record,
        userId,
        saveFailed,
        readOnly: Boolean(record?.readOnly),
        // Charts copy colors into SVG, so they re-read them when this changes
        themeKey: `${theme}:${Object.values(tokens).join()}`,
    };
    listeners.forEach((listener) => listener());
}

function onSystemChange() {
    publish();
}

function onOtherTab(event) {
    if (userId != null && event.key === appearanceKey(userId)) {
        record = readRecord(userId);
        publish();
    }
}

/** Applies the saved look before React renders. */
export function initTheme() {
    media?.removeEventListener?.("change", onSystemChange);
    media = window.matchMedia?.("(prefers-color-scheme: dark)") || null;
    media?.addEventListener?.("change", onSystemChange);
    window.removeEventListener("storage", onOtherTab);
    window.addEventListener("storage", onOtherTab);

    deviceMode = readDeviceMode();
    saveFailed = false;
    userId = getStoredUser()?.id ?? null;
    record = userId == null ? null : readRecord(userId);
    publish();
}

export function getState() {
    if (!snapshot) initTheme();
    return snapshot;
}

export function subscribe(listener) {
    listeners.add(listener);
    return () => listeners.delete(listener);
}

export function setUser(id) {
    if (id === userId) return;
    userId = id;
    record = id == null ? null : readRecord(id);
    publish();
}

/** Used by sync once the server has answered. */
export function replaceState(next) {
    record = next;
    persist();
    publish();
}

/** Changes the saved document. Signed out, only the mode can be changed. */
export function update(change) {
    const current = record ? record.document : emptyDocument(deviceMode);
    const next = change(current);
    if (record) record = { ...record, document: next, dirty: true };
    deviceMode = next.mode;
    persist();
    publish();
}

export function setMode(mode) {
    update((doc) => setDocumentMode(doc, mode, new Date().toISOString()));
}

export function toggle() {
    setMode(getState().isDark ? "light" : "dark");
}

export function useTheme() {
    const state = useSyncExternalStore(subscribe, getState);
    return { ...state, setTheme: setMode, setMode, toggle, update };
}
