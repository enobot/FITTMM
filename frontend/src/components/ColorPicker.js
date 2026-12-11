import React, { useId, useState } from "react";
import ColorWheel from "./ColorWheel";
import { hexToHsl, hexToRgb, hslToHex, rgbToHex } from "../appearance/color";
import { DEFAULT_SETS, FIXED_TOKENS } from "../appearance/palette";
import "./ColorPicker.css";

const CHANNELS = [
    ["r", "Red"],
    ["g", "Green"],
    ["b", "Blue"],
];
const SLIDERS = [
    ["h", "Hue", 360],
    ["s", "Saturation", 100],
    ["l", "Lightness", 100],
];
const SWATCHES = [...new Set([
    ...Object.values(DEFAULT_SETS.light),
    ...Object.values(DEFAULT_SETS.dark),
    ...Object.entries(FIXED_TOKENS.light).filter(([name]) => name.startsWith("--plate")).map(([, hex]) => hex),
])];

const textFor = (hex) => {
    const rgb = hexToRgb(hex);
    return { r: String(rgb.r), g: String(rgb.g), b: String(rgb.b) };
};
const fromValue = (value) => ({ value, hex: value, rgb: textFor(value), hsl: hexToHsl(value) });

const parseHex = (text) => (/^#?[0-9a-f]{6}$/i.test(text.trim()) ? `#${text.trim().replace("#", "").toUpperCase()}` : null);
const parseChannel = (text) => (/^\d{1,3}$/.test(text) && Number(text) <= 255 ? Number(text) : null);
const parseRgb = (rgb) => rgbToHex({ r: parseChannel(rgb.r), g: parseChannel(rgb.g), b: parseChannel(rgb.b) });

function ColorPicker({ label, value, onChange }) {
    const id = useId();
    const [draft, setDraft] = useState(() => fromValue(value));
    // The color was changed from outside, so what is typed here is out of date
    if (draft.value !== value) setDraft(fromValue(value));

    // Whatever I am editing keeps its own text; the other controls follow the color
    const send = (hex, keep) => {
        setDraft({ ...fromValue(hex), ...keep });
        if (hex !== value) onChange(hex);
    };

    const typeHex = (text) => {
        const hex = parseHex(text);
        if (hex) send(hex, { hex: text });
        else setDraft({ ...draft, hex: text });
    };

    const typeChannel = (key, text) => {
        const rgb = { ...draft.rgb, [key]: text };
        const hex = parseRgb(rgb);
        if (hex) send(hex, { rgb });
        else setDraft({ ...draft, rgb });
    };

    // A gray or black has no hue of its own, so I remember the one that was chosen
    const slide = (changes) => {
        const hsl = { ...draft.hsl, ...changes };
        send(hslToHex(hsl), { hsl });
    };

    return (
        <fieldset className="pick">
            <legend className="f-label">{label}</legend>
            <div className="pick-fields">
                <div className="f-field">
                    <label className="f-label" htmlFor={`${id}-hex`}>
                        HEX
                    </label>
                    <input
                        id={`${id}-hex`}
                        className="f-input"
                        value={draft.hex}
                        spellCheck="false"
                        aria-invalid={!parseHex(draft.hex)}
                        onChange={(e) => typeHex(e.target.value)}
                    />
                </div>
                {CHANNELS.map(([key, name]) => (
                    <div key={key} className="f-field">
                        <label className="f-label" htmlFor={`${id}-${key}`}>
                            {name}
                        </label>
                        <input
                            id={`${id}-${key}`}
                            className="f-input"
                            inputMode="numeric"
                            value={draft.rgb[key]}
                            aria-invalid={parseChannel(draft.rgb[key]) === null}
                            onChange={(e) => typeChannel(key, e.target.value)}
                        />
                    </div>
                ))}
            </div>
            <div className="pick-body">
                <ColorWheel
                    hue={draft.hsl.h}
                    saturation={draft.hsl.s}
                    onPick={(picked) => slide({ ...picked, l: draft.hsl.l < 5 || draft.hsl.l > 95 ? 50 : draft.hsl.l })}
                />
                <div className="pick-sliders">
                    {SLIDERS.map(([key, name, max]) => (
                        <label key={key} className="f-label">
                            {name}
                            <input
                                type="range"
                                min="0"
                                max={max}
                                value={Math.round(draft.hsl[key])}
                                onChange={(e) => slide({ [key]: Number(e.target.value) })}
                            />
                        </label>
                    ))}
                </div>
            </div>
            <div className="pick-swatches">
                {SWATCHES.map((hex) => (
                    <button
                        key={hex}
                        type="button"
                        aria-label={`Use ${hex}`}
                        style={{ background: hex }}
                        onClick={() => send(hex)}
                    />
                ))}
            </div>
        </fieldset>
    );
}

export default ColorPicker;
