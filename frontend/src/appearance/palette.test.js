import fs from "fs";
import path from "path";
import { contrastRatio } from "./color";
import { canApply, checkContrast } from "./contrast";
import { DEFAULT_SETS, deriveOtherSet, deriveTokens, FIXED_TOKENS, generatePalette } from "./palette";

const css = fs.readFileSync(path.join(__dirname, "../styles/tokens.css"), "utf8");
const block = (start) => css.slice(css.indexOf(start), css.indexOf("}", css.indexOf(start)));
const read = (text, name) => text.match(new RegExp(`${name}:\\s*(#[0-9a-fA-F]{6})`))?.[1].toUpperCase();
const light = block(":root {");
const dark = block(':root[data-theme="dark"] {');
const SOURCE = { primary: "--action", background: "--concrete", surface: "--paper", text: "--ink", secondary: "--ink", accent: "--action" };
const SEEDS = ["#000000", "#FFFFFF", "#F2B705", "#D7263D", "#1F4FBF", "#2E9E5B"];
const fails = (set, mode) => checkContrast(set, mode).filter((c) => c.kind === "fail");

test("the default sets and fixed colors match tokens.css", () => {
    for (const [key, token] of Object.entries(SOURCE)) {
        expect(DEFAULT_SETS.light[key]).toBe(read(light, token));
        expect(DEFAULT_SETS.dark[key]).toBe(read(dark, token));
    }
    for (const [name, value] of Object.entries(FIXED_TOKENS.light)) expect(value).toBe(read(light, name));
    for (const [name, value] of Object.entries(FIXED_TOKENS.dark)) expect(value).toBe(read(dark, name) || read(light, name));
});

test("derived tokens cover every name the pages use", () => {
    expect(Object.keys(deriveTokens(DEFAULT_SETS.light)).sort()).toEqual([
        "--accent", "--action", "--action-hover", "--action-ink", "--concrete", "--concrete-deep",
        "--field-rule", "--focus", "--ink", "--ink-faint", "--ink-soft", "--paper", "--rule",
        "--secondary-ink", "--secondary-rule",
    ]);
});

test("derived text, borders and focus keep their contrast", () => {
    const sets = SEEDS.flatMap((seed) => Object.values(generatePalette(seed))).concat(Object.values(DEFAULT_SETS));
    for (const set of sets) {
        const tokens = deriveTokens(set);
        for (const behind of [set.background, set.surface]) {
            expect(contrastRatio(tokens["--ink-soft"], behind)).toBeGreaterThanOrEqual(4.5);
            expect(contrastRatio(tokens["--ink-faint"], behind)).toBeGreaterThanOrEqual(4.5);
            expect(contrastRatio(tokens["--field-rule"], behind)).toBeGreaterThanOrEqual(3);
            expect(contrastRatio(tokens["--focus"], behind)).toBeGreaterThanOrEqual(3);
        }
        expect(contrastRatio(tokens["--action-ink"], tokens["--action"])).toBeGreaterThanOrEqual(4.5);
    }
});

test("a generated palette has no failing pair in either set", () => {
    for (const seed of SEEDS) {
        const made = generatePalette(seed);
        expect(fails(made.light, "light")).toEqual([]);
        expect(fails(made.dark, "dark")).toEqual([]);
    }
});

test("the other set is worked out without failures", () => {
    const made = generatePalette("#D7263D");
    expect(fails(deriveOtherSet(made.light, "dark"), "dark")).toEqual([]);
    expect(fails(deriveOtherSet(made.dark, "light"), "light")).toEqual([]);
});

test("each failure offers a fix that clears it", () => {
    let set = { ...generatePalette("#1F4FBF").light, text: "#EEEEEE" };
    const found = fails(set, "light");
    expect(found.map((c) => c.id)).toContain("text-background");
    const { fix } = found.find((c) => c.id === "text-background");
    set = { ...set, [fix.key]: fix.color };
    expect(fails(set, "light")).toEqual([]);
});

test("fixed colors are fixed by changing the background", () => {
    const set = { ...generatePalette("#1F4FBF").light, background: DEFAULT_SETS.light.background };
    const found = fails(set, "light").find((c) => c.id === "good-background");
    expect(found.fix.key).toBe("background");
});

test("a surface that hides chart or plate colors only warns", () => {
    const set = { ...generatePalette("#1F4FBF").light, surface: "#C0C0C0" };
    expect(checkContrast(set, "light").find((c) => c.id === "chart-colors").kind).toBe("warn");
});

test("applying is blocked only when body text is under 3:1", () => {
    const made = generatePalette("#1F4FBF");
    expect(canApply(made)).toBe(true);
    expect(canApply({ ...made, dark: { ...made.dark, text: made.dark.background } })).toBe(false);
});

// Most text sits on cards, which use the surface color
test("a palette with unreadable text on the surface can't be applied", () => {
    const made = generatePalette("#1F4FBF");
    expect(canApply({ ...made, light: { ...made.light, surface: made.light.text } })).toBe(false);
});
