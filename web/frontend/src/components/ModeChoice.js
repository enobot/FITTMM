import React from "react";
import { useTheme } from "../theme";
import "../pages/Volume.css";

const MODES = [
    ["system", "System"],
    ["light", "Light"],
    ["dark", "Dark"],
];
const STEPS = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 };

function ModeChoice() {
    const { mode, setMode } = useTheme();

    // Arrow keys move through a radio group, so only the chosen one is a tab stop
    const onKeyDown = (event) => {
        const step = STEPS[event.key];
        if (!step) return;
        event.preventDefault();
        const next = (MODES.findIndex(([value]) => value === mode) + step + MODES.length) % MODES.length;
        setMode(MODES[next][0]);
        event.currentTarget.children[next].focus();
    };

    return (
        <div className="vol-range" role="radiogroup" aria-label="Theme" onKeyDown={onKeyDown}>
            {MODES.map(([value, label]) => (
                <button
                    key={value}
                    type="button"
                    role="radio"
                    aria-checked={mode === value}
                    tabIndex={mode === value ? 0 : -1}
                    className="vol-range-btn"
                    onClick={() => setMode(value)}
                >
                    {label}
                </button>
            ))}
        </div>
    );
}

export default ModeChoice;
