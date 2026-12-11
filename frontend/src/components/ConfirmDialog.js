import React, { useEffect } from "react";
import "../pages/Settings.css";

// A yes or no question before something I can't take back
function ConfirmDialog({ title, children, confirmLabel, onConfirm, onCancel, busy, danger, confirmDisabled }) {
    useEffect(() => {
        const onKey = (e) => e.key === "Escape" && !busy && onCancel();
        window.addEventListener("keydown", onKey);
        return () => window.removeEventListener("keydown", onKey);
    }, [busy, onCancel]);

    return (
        <div className="set-overlay" role="presentation" onClick={() => !busy && onCancel()}>
            <div className="set-dialog" role="dialog" aria-modal="true" aria-labelledby="dlg-title" onClick={(e) => e.stopPropagation()}>
                <h2 id="dlg-title" className="set-h2">
                    {title}
                </h2>
                {children}
                <div className="set-dialog-actions">
                    <button type="button" className="f-btn f-btn--quiet" onClick={onCancel} disabled={busy} autoFocus>
                        Cancel
                    </button>
                    <button
                        type="button"
                        className={`f-btn ${danger ? "f-btn--danger" : "f-btn--primary"}`}
                        onClick={onConfirm}
                        disabled={busy || confirmDisabled}
                    >
                        {busy ? "Working…" : confirmLabel}
                    </button>
                </div>
            </div>
        </div>
    );
}

export default ConfirmDialog;
