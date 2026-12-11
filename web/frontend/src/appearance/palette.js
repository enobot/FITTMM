// A palette is only six colors per mode. Everything else the pages use is worked
// out here, so no page has to know about palettes.
import { contrastRatio, hexToOklch, hexToRgb, nearestPassing, oklchToHex, rgbToHex } from "./color";

// The default look, copied from styles/tokens.css (a test keeps them equal)
export const DEFAULT_SETS = {
    light: { primary: "#1F4FBF", secondary: "#18212B", accent: "#1F4FBF", background: "#E8EBED", surface: "#F8F9FA", text: "#18212B" },
    dark: { primary: "#6F95FF", secondary: "#E9EDF1", accent: "#6F95FF", background: "#161C22", surface: "#212A33", text: "#E9EDF1" },
};

// Success, error and plate colors mean something, so no palette changes them
const PLATES = { "--plate-red": "#D7263D", "--plate-blue": "#1F4FBF", "--plate-yellow": "#F2B705", "--plate-green": "#2E9E5B" };
export const FIXED_TOKENS = {
    light: {
        "--good": "#1F7A46", "--bad": "#B3261E", "--bad-bg": "#FBE9E7", "--good-bg": "#E6F4EC",
        ...PLATES, "--plate-white": "#F4F5F6", "--plate-black": "#2A2F35",
    },
    dark: {
        "--good": "#5CCB8A", "--bad": "#FF8A80", "--bad-bg": "#3A1D1B", "--good-bg": "#16301F",
        ...PLATES, "--plate-white": "#DFE3E7", "--plate-black": "#0D1116",
    },
};

function mix(first, second, amountOfSecond) {
    const a = hexToRgb(first);
    const b = hexToRgb(second);
    const channel = (key) => Math.round(a[key] + (b[key] - a[key]) * amountOfSecond);
    return rgbToHex({ r: channel("r"), g: channel("g"), b: channel("b") });
}

const shade = (hex, change) => {
    const color = hexToOklch(hex);
    return oklchToHex({ ...color, l: color.l + change });
};

export function deriveTokens(set) {
    const { primary, secondary, accent, background, surface, text } = set;
    const darkLook = hexToOklch(background).l < 0.6;
    const behind = [background, surface];
    const readable = (color, minimum) => nearestPassing(color, behind, minimum) || text;
    const blackInk = contrastRatio("#000000", primary) >= contrastRatio("#FFFFFF", primary);
    return {
        "--concrete": background,
        "--concrete-deep": shade(background, darkLook ? 0.04 : -0.04),
        "--paper": surface,
        "--ink": text,
        "--ink-soft": readable(mix(text, surface, 0.2), 4.5),
        "--ink-faint": readable(mix(text, surface, 0.4), 4.5),
        "--rule": mix(text, surface, 0.82),
        "--field-rule": readable(mix(text, surface, 0.5), 3),
        "--action": primary,
        "--action-hover": shade(primary, darkLook ? 0.07 : -0.07),
        "--action-ink": blackInk ? "#000000" : "#FFFFFF",
        "--focus": readable(primary, 3),
        "--secondary-ink": secondary,
        "--secondary-rule": secondary,
        "--accent": accent,
    };
}

// Lightness for each role. The light background is lighter than the default's so
// the fixed success color still reaches 4.5:1 on it.
const LEVELS = {
    light: { background: 0.955, surface: 0.985, text: 0.24, primary: 0.48, secondary: 0.42, accent: 0.52 },
    dark: { background: 0.21, surface: 0.255, text: 0.94, primary: 0.74, secondary: 0.8, accent: 0.76 },
};

/** Builds one set from a hue and chroma for each strong color. */
function buildSet(mode, seeds) {
    const level = LEVELS[mode];
    const tint = Math.min(seeds.primary.c, 0.012);
    const neutral = (role) => oklchToHex({ l: level[role], c: tint, h: seeds.primary.h });
    const background = neutral("background");
    const surface = neutral("surface");
    const strong = (role) => {
        const start = oklchToHex({ ...seeds[role], l: level[role] });
        return nearestPassing(start, [background, surface], 4.5) || neutral("text");
    };
    return {
        primary: strong("primary"),
        secondary: strong("secondary"),
        accent: strong("accent"),
        background,
        surface,
        text: neutral("text"),
    };
}

export function generatePalette(seedHex) {
    const seed = hexToOklch(seedHex);
    const seeds = {
        primary: seed,
        secondary: { c: seed.c * 0.5, h: (seed.h + 30) % 360 },
        accent: { c: seed.c, h: (seed.h + 180) % 360 },
    };
    return { light: buildSet("light", seeds), dark: buildSet("dark", seeds) };
}

/** The dark version of a light set, or the other way round, keeping its hues. */
export function deriveOtherSet(set, targetMode) {
    return buildSet(targetMode, {
        primary: hexToOklch(set.primary),
        secondary: hexToOklch(set.secondary),
        accent: hexToOklch(set.accent),
    });
}
