// WCAG 2.2 AA checks for a palette, each with the smallest change that would pass.
import { contrastRatio, nearestPassing } from "./color";
import { DEFAULT_SETS, FIXED_TOKENS } from "./palette";

// The progress chart lines, from components/MyProgress.js
const LINE_COLORS = {
    light: ["#2A78D6", "#EB6834", "#1BAF7A"],
    dark: ["#3987E5", "#D95926", "#199E70"],
};
const BEHIND = ["background", "surface"];

export function checkContrast(set, mode) {
    const results = [];
    const check = (id, label, color, behind, minimum, fix) => {
        const ratio = contrastRatio(color, behind);
        if (ratio < minimum) results.push({ id, label, ratio, minimum, fix: fix(), kind: "fail" });
    };
    // A fix has to work on the background and the surface at once
    const change = (key, against, minimum) => () => {
        const color = nearestPassing(set[key], against, minimum);
        return color ? { key, color } : null;
    };
    const behind = BEHIND.map((key) => set[key]);

    for (const place of BEHIND) {
        check(`text-${place}`, `Text on ${place}`, set.text, set[place], 4.5, change("text", behind, 4.5));
        check(`primary-${place}`, `Links and buttons on ${place}`, set.primary, set[place], 4.5, change("primary", behind, 4.5));
        check(`secondary-${place}`, `Secondary buttons on ${place}`, set.secondary, set[place], 4.5, change("secondary", behind, 4.5));
        for (const [name, label] of [["good", "Success"], ["bad", "Error"]]) {
            const fixed = FIXED_TOKENS[mode];
            check(`${name}-${place}`, `${label} messages on ${place}`, fixed[`--${name}`], set[place], 4.5,
                change(place, [fixed["--good"], fixed["--bad"]], 4.5));
        }
    }
    check("accent-surface", "Progress fills on surface", set.accent, set.surface, 3, change("accent", [set.surface], 3));

    const usual = DEFAULT_SETS[mode].surface;
    const dataColors = [...LINE_COLORS[mode], ...Object.entries(FIXED_TOKENS[mode])
        .filter(([name]) => name.startsWith("--plate")).map(([, value]) => value)];
    const harder = dataColors.filter((c) => contrastRatio(c, set.surface) < contrastRatio(c, usual) - 0.1);
    // Some plates are faint even in the default look, so I only warn when one got worse and is under 3:1
    if (harder.some((c) => contrastRatio(c, set.surface) < 3)) {
        const lowest = Math.min(...harder.map((c) => contrastRatio(c, set.surface)));
        results.push({
            id: "chart-colors",
            label: "Some chart and plate colors are harder to see on this surface",
            ratio: lowest,
            minimum: 3,
            fix: { key: "surface", color: usual },
            kind: "warn",
        });
    }
    return results;
}

export function canApply(palette) {
    return ["light", "dark"].every((mode) =>
        BEHIND.every((place) => contrastRatio(palette[mode].text, palette[mode][place]) >= 3));
}
