import React from "react";
import { FIXED_TOKENS, deriveTokens } from "../appearance/palette";
import "./ThemePreview.css";

// A small sample of the app. The colors are set on this box alone, so trying a
// palette never changes the page around it.
function ThemePreview({ set, mode }) {
    const style = { ...FIXED_TOKENS[mode], ...deriveTokens(set), colorScheme: mode };
    return (
        <div className="prev" style={style} role="img" aria-label={`Preview of the ${mode} colors`}>
            <div className="prev-card">
                <span className="f-display prev-title">Today</span>
                <span>Back squat, 5 sets of 5</span>
                <span className="prev-soft">Last time: 100 kg</span>
                <span className="prev-row">
                    <span className="f-btn f-btn--primary">Record</span>
                    <span className="f-btn f-btn--quiet">Edit plan</span>
                    <span className="prev-link">History</span>
                </span>
                <span className="f-input prev-input">Weight</span>
                <span className="f-alert f-alert--ok">Workout saved.</span>
                <span className="f-alert">Enter your reps.</span>
                <span className="prev-goal">
                    <span />
                </span>
                <span className="prev-chart">
                    {["--action", "--plate-red", "--plate-yellow", "--plate-green", "--action"].map((token, index) => (
                        <span key={index} style={{ background: `var(${token})`, height: `${40 + index * 14}%` }} />
                    ))}
                </span>
            </div>
        </div>
    );
}

export default ThemePreview;
