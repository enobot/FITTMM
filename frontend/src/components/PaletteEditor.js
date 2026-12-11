import React, { useState } from "react";
import ColorPicker from "./ColorPicker";
import ThemePreview from "./ThemePreview";
import { COLOR_KEYS, MAX_NAME_LENGTH } from "../appearance/document";
import { canApply, checkContrast } from "../appearance/contrast";
import { deriveOtherSet, generatePalette } from "../appearance/palette";
import "./PaletteEditor.css";

const SETS = [
    ["light", "Light"],
    ["dark", "Dark"],
];
const otherOf = (mode) => (mode === "light" ? "dark" : "light");
const title = (key) => key.charAt(0).toUpperCase() + key.slice(1);

function PaletteEditor({ palette, startMode = "light", onSave, onCancel }) {
    const [draft, setDraft] = useState(palette);
    const [mode, setMode] = useState(startMode);
    const [color, setColor] = useState("primary");
    const [seed, setSeed] = useState(palette.light.primary);
    const [error, setError] = useState("");

    const set = draft[mode];
    const issues = checkContrast(set, mode);

    // The generated set follows my edits until I change it myself
    const change = (key, hex) =>
        setDraft((d) => {
            const next = { ...d, [mode]: { ...d[mode], [key]: hex } };
            if (d.generated === mode) next.generated = null;
            else if (d.generated) next[d.generated] = deriveOtherSet(next[mode], d.generated);
            return next;
        });

    const generate = () =>
        setDraft((d) => ({ ...d, ...generatePalette(seed.toUpperCase()), generated: otherOf(mode) }));

    const submit = (event) => {
        event.preventDefault();
        setError("");
        try {
            onSave(draft);
        } catch (err) {
            setError(err.message);
        }
    };

    return (
        <form className="edit" onSubmit={submit} noValidate aria-label="Palette editor">
            <div className="edit-controls">
                <div className="f-field">
                    <label className="f-label" htmlFor="edit-name">
                        Palette name
                    </label>
                    <input
                        id="edit-name"
                        className="f-input"
                        value={draft.name}
                        maxLength={MAX_NAME_LENGTH}
                        onChange={(e) => setDraft({ ...draft, name: e.target.value })}
                        autoFocus
                    />
                </div>

                <div className="edit-row">
                    <label className="f-label edit-seed">
                        Starting color
                        <input type="color" value={seed.toLowerCase()} onChange={(e) => setSeed(e.target.value)} />
                    </label>
                    <button type="button" className="f-btn f-btn--quiet" onClick={generate}>
                        Generate from one color
                    </button>
                </div>

                <div className="vol-range" role="radiogroup" aria-label="Which colors to edit">
                    {SETS.map(([value, label]) => (
                        <button
                            key={value}
                            type="button"
                            role="radio"
                            aria-checked={mode === value}
                            className="vol-range-btn"
                            onClick={() => setMode(value)}
                        >
                            {label}
                        </button>
                    ))}
                </div>

                <div className="edit-colors">
                    {COLOR_KEYS.map((key) => (
                        <button
                            key={key}
                            type="button"
                            className="edit-color"
                            aria-pressed={color === key}
                            onClick={() => setColor(key)}
                        >
                            <span style={{ background: set[key] }} aria-hidden="true" />
                            {title(key)} {set[key]}
                        </button>
                    ))}
                </div>
                <ColorPicker
                    key={`${mode}-${color}`}
                    label={title(color)}
                    value={set[color]}
                    onChange={(hex) => change(color, hex)}
                />
            </div>

            <div className="edit-result">
                <ThemePreview set={set} mode={mode} />
                <h3 className="edit-h3">Readability</h3>
                {issues.length === 0 ? <p className="app-note">These colors pass the contrast checks.</p> : null}
                <ul className="edit-issues">
                    {issues.map((issue) => (
                        <li key={issue.id}>
                            <span>
                                {issue.label}: {issue.ratio.toFixed(2)} to 1, needs {issue.minimum} to 1
                            </span>
                            {issue.fix ? (
                                <button type="button" className="f-link" onClick={() => change(issue.fix.key, issue.fix.color)}>
                                    Use {issue.fix.color} for {issue.fix.key}
                                </button>
                            ) : (
                                <span className="app-note">Change this color or the one behind it.</span>
                            )}
                        </li>
                    ))}
                </ul>
                {checkContrast(draft[otherOf(mode)], otherOf(mode)).length ? (
                    <p className="app-note">The {otherOf(mode)} colors also have warnings.</p>
                ) : null}
                {canApply(draft) ? null : (
                    <p className="app-note">Text is too hard to read, so this palette can be saved but not applied.</p>
                )}
            </div>

            <div className="edit-row edit-end">
                <button type="submit" className="f-btn f-btn--primary">
                    Save palette
                </button>
                <button type="button" className="f-btn f-btn--quiet" onClick={onCancel}>
                    Cancel
                </button>
                {error ? (
                    <p className="f-alert" role="alert">
                        {error}
                    </p>
                ) : null}
            </div>
        </form>
    );
}

export default PaletteEditor;
