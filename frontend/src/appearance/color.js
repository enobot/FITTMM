// I keep all the color math here so the palette, the contrast checks and the
// color picker agree with each other.

export function isHexColor(value) {
    return typeof value === "string" && /^#[0-9a-fA-F]{6}$/.test(value);
}

export function hexToRgb(hex) {
    return {
        r: parseInt(hex.slice(1, 3), 16),
        g: parseInt(hex.slice(3, 5), 16),
        b: parseInt(hex.slice(5, 7), 16),
    };
}

export function rgbToHex({ r, g, b }) {
    const channels = [r, g, b];
    if (!channels.every((c) => Number.isInteger(c) && c >= 0 && c <= 255)) return null;
    return "#" + channels.map((c) => c.toString(16).padStart(2, "0")).join("").toUpperCase();
}

function toLinear(channel) {
    const c = channel / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
}

function fromLinear(value) {
    return value <= 0.0031308 ? value * 12.92 : 1.055 * value ** (1 / 2.4) - 0.055;
}

function luminance(hex) {
    const { r, g, b } = hexToRgb(hex);
    return 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b);
}

export function contrastRatio(a, b) {
    const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x);
    return (light + 0.05) / (dark + 0.05);
}

// OKLCH (Björn Ottosson's formulas) lets me change lightness without the hue drifting.
export function hexToOklch(hex) {
    const rgb = hexToRgb(hex);
    const [r, g, b] = [rgb.r, rgb.g, rgb.b].map(toLinear);
    const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
    const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
    const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
    const lightness = 0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s;
    const aAxis = 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s;
    const bAxis = 0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s;
    const hue = (Math.atan2(bAxis, aAxis) * 180) / Math.PI;
    return { l: lightness, c: Math.hypot(aAxis, bAxis), h: (hue + 360) % 360 };
}

function oklchToLinearRgb({ l, c, h }) {
    const aAxis = c * Math.cos((h * Math.PI) / 180);
    const bAxis = c * Math.sin((h * Math.PI) / 180);
    const long = (l + 0.3963377774 * aAxis + 0.2158037573 * bAxis) ** 3;
    const medium = (l - 0.1055613458 * aAxis - 0.0638541728 * bAxis) ** 3;
    const short = (l - 0.0894841775 * aAxis - 1.291485548 * bAxis) ** 3;
    return [
        4.0767416621 * long - 3.3077115913 * medium + 0.2309699292 * short,
        -1.2684380046 * long + 2.6097574011 * medium - 0.3413193965 * short,
        -0.0041960863 * long - 0.7034186147 * medium + 1.707614701 * short,
    ];
}

const fitsScreen = (rgb) => rgb.every((v) => v >= -0.0001 && v <= 1.0001);

export function oklchToHex({ l, c, h }) {
    const lightness = Math.min(1, Math.max(0, l));
    let rgb = oklchToLinearRgb({ l: lightness, c, h });
    if (!fitsScreen(rgb)) {
        // Too colorful for a screen, so I lower the chroma until it fits
        let low = 0;
        let high = c;
        for (let step = 0; step < 24; step += 1) {
            const middle = (low + high) / 2;
            if (fitsScreen(oklchToLinearRgb({ l: lightness, c: middle, h }))) low = middle;
            else high = middle;
        }
        rgb = oklchToLinearRgb({ l: lightness, c: low, h });
    }
    const [r, g, b] = rgb.map((v) => Math.round(fromLinear(Math.min(1, Math.max(0, v))) * 255));
    return rgbToHex({ r, g, b });
}

/** The color closest in lightness that reaches the ratio against every color given, or null. */
export function nearestPassing(color, against, minimum) {
    const passes = (hex) => against.every((other) => contrastRatio(hex, other) >= minimum);
    if (passes(color)) return color;
    const start = hexToOklch(color);
    for (let step = 1; step <= 1000; step += 1) {
        for (const l of [start.l - step / 1000, start.l + step / 1000]) {
            if (l < 0 || l > 1) continue;
            const candidate = oklchToHex({ ...start, l });
            if (passes(candidate)) return candidate;
        }
    }
    return null;
}

// The picker's wheel and sliders use plain HSL, which is easy to steer by hand
export function hexToHsl(hex) {
    const { r, g, b } = hexToRgb(hex);
    const [red, green, blue] = [r / 255, g / 255, b / 255];
    const max = Math.max(red, green, blue);
    const min = Math.min(red, green, blue);
    const spread = max - min;
    const l = (max + min) / 2;
    const s = spread === 0 ? 0 : spread / (1 - Math.abs(2 * l - 1));
    let h = 0;
    if (spread !== 0) {
        if (max === red) h = ((green - blue) / spread + 6) % 6;
        else if (max === green) h = (blue - red) / spread + 2;
        else h = (red - green) / spread + 4;
    }
    return { h: h * 60, s: s * 100, l: l * 100 };
}

export function hslToHex({ h, s, l }) {
    const lightness = l / 100;
    const spread = (s / 100) * Math.min(lightness, 1 - lightness);
    const channel = (offset) => {
        const k = (offset + h / 30) % 12;
        return Math.round((lightness - spread * Math.max(-1, Math.min(k - 3, 9 - k, 1))) * 255);
    };
    return rgbToHex({ r: channel(0), g: channel(8), b: channel(4) });
}
