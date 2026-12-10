import React from "react";
import "./TargetFields.css";

const NUMBERS = [
  { key: "sets", label: "Sets", min: 1, max: 20 },
  { key: "reps", label: "Reps from", min: 1, max: 100 },
  { key: "reps_max", label: "Reps to", min: 1, max: 100 },
  { key: "rest_seconds", label: "Rest (s)", min: 0, max: 600, step: 15 },
];

/** The sets, rep range and rest inputs for one planned exercise. */
function TargetFields({ name, target, onChange }) {
  return (
    <div className="target-fields">
      {NUMBERS.map(({ key, label, ...limits }) => (
        <label key={key}>
          <span>{label}</span>
          <input
            type="number"
            {...limits}
            value={target?.[key] ?? ""}
            aria-label={`${label} for ${name}`}
            onChange={(e) => onChange({ ...target, [key]: e.target.value })}
          />
        </label>
      ))}
    </div>
  );
}

export default TargetFields;
