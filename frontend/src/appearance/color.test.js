import { contrastRatio, hexToOklch, hexToRgb, isHexColor, nearestPassing, oklchToHex, rgbToHex } from "./color";

test("contrast ratios match the WCAG formula", () => {
    expect(contrastRatio("#000000", "#FFFFFF")).toBeCloseTo(21, 2);
    expect(contrastRatio("#777777", "#FFFFFF")).toBeCloseTo(4.48, 2);
});

test("conversions round trip", () => {
    expect(rgbToHex(hexToRgb("#1F4FBF"))).toBe("#1F4FBF");
    for (const hex of ["#F2B705", "#000000", "#FFFFFF", "#D7263D", "#2E9E5B"]) {
        expect(oklchToHex(hexToOklch(hex))).toBe(hex);
    }
});

test("only #RRGGBB and whole RGB channels are accepted", () => {
    expect(isHexColor("#a1B2c3")).toBe(true);
    for (const bad of ["red;}", "#FFF", "#GGGGGG", null, 12, "#123456 "]) {
        expect(isHexColor(bad)).toBe(false);
    }
    expect(rgbToHex({ r: 256, g: 0, b: 0 })).toBeNull();
    expect(rgbToHex({ r: -1, g: 0, b: 0 })).toBeNull();
    expect(rgbToHex({ r: 1.5, g: 0, b: 0 })).toBeNull();
});

test("nearestPassing finds a color that reaches the ratio", () => {
    const fixed = nearestPassing("#7B8692", ["#F8F9FA"], 4.5);
    expect(contrastRatio(fixed, "#F8F9FA")).toBeGreaterThanOrEqual(4.5);
    expect(nearestPassing("#000000", ["#FFFFFF"], 4.5)).toBe("#000000");
    expect(nearestPassing("#808080", ["#000000", "#FFFFFF"], 7)).toBeNull();
});
