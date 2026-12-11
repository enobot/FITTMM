import { COLOR_KEYS } from "./document";
import { canApply, checkContrast } from "./contrast";
import { PRESETS } from "./presets";

test("the approved presets are offered in order", () => {
    expect(PRESETS.map((p) => [p.id, p.name])).toEqual([
        ["preset-forest", "Forest"],
        ["preset-ember", "Ember"],
        ["preset-plum", "Plum"],
        ["preset-lagoon", "Lagoon"],
        ["preset-graphite", "Graphite"],
    ]);
});

// A chart color that is a little fainter may warn, but nothing is allowed to fail
test.each(["Forest", "Ember", "Plum", "Lagoon", "Graphite"])("%s passes the contrast checks", (name) => {
    const preset = PRESETS.find((p) => p.name === name);
    for (const mode of ["light", "dark"]) {
        expect(Object.keys(preset[mode])).toEqual(COLOR_KEYS);
        Object.values(preset[mode]).forEach((hex) => expect(hex).toMatch(/^#[0-9A-F]{6}$/));
        expect(checkContrast(preset[mode], mode).filter((issue) => issue.kind === "fail")).toEqual([]);
    }
    expect(canApply(preset)).toBe(true);
});
