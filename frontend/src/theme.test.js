import fs from "fs";
import path from "path";
import { addPalette, setActive } from "./appearance/document";
import { deriveTokens, generatePalette } from "./appearance/palette";
import { getState, initTheme, setMode, setUser, toggle, update } from "./theme";

const root = document.documentElement;
const NOW = "2026-12-10T10:00:00Z";
let systemDark;
let listeners;

beforeEach(() => {
    localStorage.clear();
    root.removeAttribute("style");
    systemDark = false;
    listeners = new Set();
    window.matchMedia = () => ({
        get matches() { return systemDark; },
        addEventListener: (_, fn) => listeners.add(fn),
        removeEventListener: (_, fn) => listeners.delete(fn),
    });
});

const changeSystem = (dark) => {
    systemDark = dark;
    listeners.forEach((fn) => fn());
};

const useCustomPalette = () => update((doc) => {
    const next = addPalette(doc, { name: "Run", ...generatePalette("#D7263D") }, NOW);
    return setActive(next, next.palettes[0].id, NOW);
});

test("stored dark stays dark", () => {
    localStorage.setItem("fittmm_theme", "dark");
    initTheme();
    expect(root.dataset.theme).toBe("dark");
    expect(getState().mode).toBe("dark");
});

test("no stored value follows the system and keeps following changes", () => {
    initTheme();
    expect(root.dataset.theme).toBe("light");
    changeSystem(true);
    expect(root.dataset.theme).toBe("dark");
});

test("toggle sets an explicit mode", () => {
    initTheme();
    toggle();
    expect(getState().mode).toBe("dark");
    expect(localStorage.getItem("fittmm_theme")).toBe("dark");
    changeSystem(false);
    expect(root.dataset.theme).toBe("dark");
    setMode("system");
    expect(localStorage.getItem("fittmm_theme")).toBeNull();
});

test("default palette sets no inline variables", () => {
    initTheme();
    setUser(7);
    setMode("dark");
    expect(root.getAttribute("style")).toBeFalsy();
});

test("a custom palette sets them and going back removes them all", () => {
    initTheme();
    setUser(7);
    useCustomPalette();
    const { light, dark } = getState().document.palettes[0];
    expect(root.style.getPropertyValue("--action")).toBe(deriveTokens(light)["--action"]);
    setMode("dark");
    expect(root.style.getPropertyValue("--action")).toBe(deriveTokens(dark)["--action"]);
    setUser(null);
    expect(root.getAttribute("style")).toBeFalsy();
});

test("the saved palette is back before the first draw", () => {
    initTheme();
    setUser(7);
    useCustomPalette();
    const action = root.style.getPropertyValue("--action");
    localStorage.setItem("fittmm_user", JSON.stringify({ id: 7 }));
    root.removeAttribute("style");
    initTheme();
    expect(root.style.getPropertyValue("--action")).toBe(action);
    expect(getState().record.dirty).toBe(true);
});

test("blocked localStorage still applies the theme and reports saveFailed", () => {
    initTheme();
    setUser(7);
    const blocked = jest.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
        throw new Error("blocked");
    });
    setMode("dark");
    blocked.mockRestore();
    expect(root.dataset.theme).toBe("dark");
    expect(getState().saveFailed).toBe(true);
});

test("a damaged copy gives the default look", () => {
    localStorage.setItem("fittmm_user", JSON.stringify({ id: 7 }));
    for (const bad of ["{nope", "null", JSON.stringify({ document: { schemaVersion: 1, palettes: "x" } })]) {
        localStorage.setItem("fittmm_appearance:7", bad);
        initTheme();
        expect(root.getAttribute("style")).toBeFalsy();
        expect(getState().document.palettes).toEqual([]);
    }
});

test("a copy from a newer version is left untouched", () => {
    const newer = JSON.stringify({ document: { schemaVersion: 2 }, revision: 3 });
    localStorage.setItem("fittmm_user", JSON.stringify({ id: 7 }));
    localStorage.setItem("fittmm_appearance:7", newer);
    initTheme();
    setMode("dark");
    expect(getState().readOnly).toBe(true);
    expect(localStorage.getItem("fittmm_appearance:7")).toBe(newer);
});

test("tokens.css defines every variable a palette can set", () => {
    const css = fs.readFileSync(path.join(__dirname, "styles/tokens.css"), "utf8");
    for (const name of Object.keys(deriveTokens(generatePalette("#1F4FBF").light))) {
        expect(css).toContain(`${name}:`);
    }
});

// Some older styles hard-code grays, and I only override those for a custom palette
test("the page is marked while a custom palette is on", () => {
    initTheme();
    setUser(7);
    expect(root).not.toHaveAttribute("data-palette");
    useCustomPalette();
    expect(root).toHaveAttribute("data-palette", "custom");
    setUser(null);
    expect(root).not.toHaveAttribute("data-palette");
});

// A synced or hand-edited copy never went past the Apply button
test("an unreadable palette in use falls back to the default look", () => {
    initTheme();
    setUser(7);
    useCustomPalette();
    update((doc) => {
        const [palette] = doc.palettes;
        const light = { ...palette.light, surface: palette.light.text };
        return { ...doc, palettes: [{ ...palette, light }] };
    });
    expect(root.getAttribute("style")).toBeFalsy();
    expect(root).not.toHaveAttribute("data-palette");
});
