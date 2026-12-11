// The saved appearance format. Export, import and the Android app will reuse it,
// so every change to it needs a new schemaVersion.
import { isHexColor } from "./color";

export const SCHEMA_VERSION = 1;
export const DEFAULT_ID = "fittmm-default";
export const MAX_PALETTES = 20;
// Two devices that are merged can go over the limit above, so storage allows more
export const MAX_STORED_PALETTES = 40;
export const MAX_TOMBSTONES = 100;
export const MAX_NAME_LENGTH = 40;
export const EPOCH = "1970-01-01T00:00:00Z";
export const COLOR_KEYS = ["primary", "secondary", "accent", "background", "surface", "text"];
export const MODES = ["system", "light", "dark"];

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const PRESET_ID = /^preset-[a-z][a-z-]*$/;

export function emptyDocument(mode = "system") {
    return {
        schemaVersion: SCHEMA_VERSION,
        mode,
        activePaletteId: DEFAULT_ID,
        settingsUpdatedAt: EPOCH,
        palettes: [],
        deletedPalettes: [],
    };
}

const isTime = (value) => typeof value === "string" && !Number.isNaN(Date.parse(value));
const isName = (value) =>
    typeof value === "string" && value.trim().length > 0 && value.length <= MAX_NAME_LENGTH;
const isSet = (set) => Boolean(set) && COLOR_KEYS.every((key) => isHexColor(set[key]));
const copySet = (set) => Object.fromEntries(COLOR_KEYS.map((key) => [key, set[key].toUpperCase()]));

function isPalette(p) {
    return Boolean(p) && UUID.test(p.id) && isName(p.name) && isSet(p.light) && isSet(p.dark) &&
        [null, "light", "dark"].includes(p.generated) && isTime(p.updatedAt);
}

/** Reads untrusted JSON (browser storage or the server) and keeps only what I recognise. */
export function parseDocument(raw) {
    const bad = { status: "invalid", document: emptyDocument() };
    let data = raw;
    if (typeof raw === "string") {
        try {
            data = JSON.parse(raw);
        } catch {
            return bad;
        }
    }
    if (!data || typeof data !== "object") return bad;
    if (Number.isInteger(data.schemaVersion) && data.schemaVersion > SCHEMA_VERSION) {
        return { status: "newer", document: emptyDocument() };
    }
    const { mode, activePaletteId, settingsUpdatedAt, palettes, deletedPalettes, resetAt } = data;
    const valid =
        data.schemaVersion === SCHEMA_VERSION &&
        MODES.includes(mode) &&
        (activePaletteId === DEFAULT_ID || PRESET_ID.test(activePaletteId) || UUID.test(activePaletteId)) &&
        isTime(settingsUpdatedAt) &&
        Array.isArray(palettes) && palettes.length <= MAX_STORED_PALETTES && palettes.every(isPalette) &&
        Array.isArray(deletedPalettes) && deletedPalettes.length <= MAX_TOMBSTONES &&
        deletedPalettes.every((d) => d && UUID.test(d.id) && isTime(d.deletedAt)) &&
        (resetAt == null || isTime(resetAt));
    if (!valid) return bad;
    const document = {
        schemaVersion: SCHEMA_VERSION,
        mode,
        activePaletteId,
        settingsUpdatedAt,
        palettes: palettes.map((p) => ({
            id: p.id,
            name: p.name,
            light: copySet(p.light),
            dark: copySet(p.dark),
            generated: p.generated,
            updatedAt: p.updatedAt,
        })),
        deletedPalettes: deletedPalettes.map((d) => ({ id: d.id, deletedAt: d.deletedAt })),
    };
    if (resetAt != null) document.resetAt = resetAt;
    return { status: "ok", document };
}

// crypto.randomUUID only exists on https, and I also test over my home network
function newId() {
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function cleanName(name) {
    const trimmed = String(name || "").trim();
    if (!trimmed) throw new Error("Give your palette a name.");
    if (trimmed.length > MAX_NAME_LENGTH) throw new Error(`Names can be up to ${MAX_NAME_LENGTH} characters.`);
    return trimmed;
}

export function addPalette(doc, { name, light, dark, generated = null }, now) {
    if (doc.palettes.length >= MAX_PALETTES) {
        throw new Error(`You can save ${MAX_PALETTES} palettes. Delete one to add another.`);
    }
    const palette = {
        id: newId(),
        name: cleanName(name),
        light: copySet(light),
        dark: copySet(dark),
        generated,
        updatedAt: now,
    };
    return { ...doc, palettes: [...doc.palettes, palette] };
}

export function updatePalette(doc, id, changes, now) {
    const palettes = doc.palettes.map((p) => {
        if (p.id !== id) return p;
        const next = { ...p, ...changes, id, updatedAt: now };
        next.name = cleanName(next.name);
        next.light = copySet(next.light);
        next.dark = copySet(next.dark);
        return next;
    });
    return { ...doc, palettes };
}

export function duplicatePalette(doc, id, now) {
    const original = doc.palettes.find((p) => p.id === id);
    if (!original) return doc;
    const name = `${original.name.slice(0, MAX_NAME_LENGTH - 5)} copy`;
    return addPalette(doc, { ...original, name }, now);
}

export function setActive(doc, id, now) {
    return { ...doc, activePaletteId: id, settingsUpdatedAt: now };
}

export function setMode(doc, mode, now) {
    return { ...doc, mode, settingsUpdatedAt: now };
}

export function deletePalette(doc, id, now) {
    const next = {
        ...doc,
        palettes: doc.palettes.filter((p) => p.id !== id),
        deletedPalettes: [{ id, deletedAt: now }, ...doc.deletedPalettes].slice(0, MAX_TOMBSTONES),
    };
    return doc.activePaletteId === id ? setActive(next, DEFAULT_ID, now) : next;
}

export function restoreDefaults(doc, now) {
    return { ...doc, mode: "system", activePaletteId: DEFAULT_ID, settingsUpdatedAt: now };
}
