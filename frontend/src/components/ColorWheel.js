import React from "react";
import "./ColorPicker.css";

// Hue goes around the wheel and saturation out from the middle. The sliders next
// to it do the same job from the keyboard, so screen readers skip the wheel.
function ColorWheel({ hue, saturation, onPick }) {
    const pick = (event) => {
        const box = event.currentTarget.getBoundingClientRect();
        const radius = box.width / 2;
        const x = event.clientX - box.left - radius;
        const y = event.clientY - box.top - radius;
        onPick({
            h: ((Math.atan2(x, -y) * 180) / Math.PI + 360) % 360,
            s: Math.min(1, Math.hypot(x, y) / radius) * 100,
        });
    };

    const angle = (hue * Math.PI) / 180;
    const marker = {
        left: `${50 + Math.sin(angle) * saturation * 0.5}%`,
        top: `${50 - Math.cos(angle) * saturation * 0.5}%`,
    };

    return (
        <div
            className="pick-wheel"
            data-testid="color-wheel"
            aria-hidden="true"
            onPointerDown={(event) => {
                event.currentTarget.setPointerCapture?.(event.pointerId);
                pick(event);
            }}
            onPointerMove={(event) => {
                if (event.buttons === 1) pick(event);
            }}
        >
            <span className="pick-marker" style={marker} />
        </div>
    );
}

export default ColorWheel;
