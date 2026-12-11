import React, { useCallback, useState, useSyncExternalStore } from "react";
import { Link } from "react-router-dom";
import TopNav from "../components/TopNav";
import ModeChoice from "../components/ModeChoice";
import ConfirmDialog from "../components/ConfirmDialog";
import PaletteEditor from "../components/PaletteEditor";
import {
    COLOR_KEYS,
    DEFAULT_ID,
    MAX_NAME_LENGTH,
    MAX_PALETTES,
    addPalette,
    deletePalette,
    duplicatePalette,
    restoreDefaults,
    setActive,
    updatePalette,
} from "../appearance/document";
import { canApply } from "../appearance/contrast";
import { DEFAULT_SETS } from "../appearance/palette";
import { PRESETS } from "../appearance/presets";
import { getSyncStatus, subscribeSync } from "../appearance/sync";
import { useTheme } from "../theme";
import "./Appearance.css";

const FITTMM = { id: DEFAULT_ID, name: "FITTMM", ...DEFAULT_SETS };

const SYNC_MESSAGES = {
    offline: "You're offline or the server can't be reached. Your changes stay in this browser and are sent when the connection returns.",
    unavailable: "Your palettes are saved only in this browser for now. The server can't sync them yet.",
    rejected: "The server did not accept your latest change, so it is only in this browser.",
};

const now = () => new Date().toISOString();

// A new palette starts from the default look, with its dark colors following
const blank = () => ({ name: "", ...DEFAULT_SETS, generated: "dark" });

function Swatches({ set }) {
    return (
        <span className="app-swatches" aria-hidden="true">
            {COLOR_KEYS.map((key) => (
                <span key={key} style={{ background: set[key] }} />
            ))}
        </span>
    );
}

function RenameForm({ name, onSave, onCancel }) {
    const [value, setValue] = useState(name);
    const [error, setError] = useState("");

    const submit = (event) => {
        event.preventDefault();
        try {
            onSave(value);
        } catch (err) {
            setError(err.message);
        }
    };

    return (
        <form className="app-rename" onSubmit={submit} noValidate>
            <div className="f-field">
                <label className="f-label" htmlFor="app-new-name">
                    New name
                </label>
                <input
                    id="app-new-name"
                    className="f-input"
                    value={value}
                    maxLength={MAX_NAME_LENGTH}
                    onChange={(e) => setValue(e.target.value)}
                    autoFocus
                />
            </div>
            <button type="submit" className="f-btn f-btn--primary">
                Save name
            </button>
            <button type="button" className="f-btn f-btn--quiet" onClick={onCancel}>
                Cancel
            </button>
            {error ? (
                <p className="f-alert" role="alert">
                    {error}
                </p>
            ) : null}
        </form>
    );
}

function PaletteCard({ palette, theme, active, locked, onApply, children }) {
    const readable = canApply(palette);
    const reason = `app-why-${palette.id}`;
    return (
        <li className="app-card">
            <div className="app-card-head">
                <strong>{palette.name}</strong>
                {active ? <span className="app-in-use">In use</span> : null}
            </div>
            <Swatches set={palette[theme]} />
            <div className="app-actions">
                <button
                    type="button"
                    className="f-btn f-btn--quiet"
                    aria-label={`Apply ${palette.name}`}
                    aria-describedby={readable ? undefined : reason}
                    disabled={locked || active || !readable}
                    onClick={onApply}
                >
                    Apply
                </button>
                {children}
            </div>
            {readable ? null : (
                <p id={reason} className="app-note">
                    Its text is too hard to read on its background, so it can't be applied.
                </p>
            )}
        </li>
    );
}

function Appearance() {
    const { theme, document, record, readOnly, saveFailed, update } = useTheme();
    const sync = useSyncExternalStore(subscribeSync, getSyncStatus);
    const [renaming, setRenaming] = useState(null);
    const [asking, setAsking] = useState(null); // "restore" or a palette to delete
    const [editing, setEditing] = useState(null); // "new" or the palette being edited
    const close = useCallback(() => setAsking(null), []);

    // Without the account's record, or with a newer one, nothing here would be kept
    const locked = !record || readOnly;
    const full = document.palettes.length >= MAX_PALETTES;
    const isActive = (id) => document.activePaletteId === id;
    const apply = (id) => update((doc) => setActive(doc, id, now()));

    const savePalette = ({ name, light, dark, generated }) => {
        const changes = { name, light, dark, generated };
        // Saving the palette on screen changes the page at once
        if (editing !== "new" && isActive(editing.id) && !canApply(changes)) {
            throw new Error("This palette is in use and its text would be too hard to read. Fix the text color first.");
        }
        update((doc) =>
            // Another device may have deleted it while I was editing, so I keep my work as a new one
            doc.palettes.some((p) => p.id === editing.id)
                ? updatePalette(doc, editing.id, changes, now())
                : addPalette(doc, changes, now())
        );
        setEditing(null);
    };

    const messages = [
        !record && "Your account's settings haven't loaded yet, so palettes can't be changed.",
        readOnly && "A newer version of FITTMM saved your appearance settings. Reload the page to get it.",
        saveFailed && "This browser is not saving your settings, so they may be gone next time.",
        !readOnly && SYNC_MESSAGES[sync.status],
        sync.overwritten.length > 0 &&
            `Another device changed these palettes more recently, so your older edits were replaced: ${sync.overwritten.join(", ")}.`,
    ].filter(Boolean);

    return (
        <div className="page">
            <TopNav />
            <main className="app">
                <p className="app-crumb">
                    <Link to="/settings" className="f-link">
                        Settings
                    </Link>{" "}
                    / Personalization
                </p>
                <h1 className="f-display app-title">Appearance</h1>

                <div role="status">
                    {messages.map((message) => (
                        <p key={message} className="f-alert">
                            {message}
                        </p>
                    ))}
                </div>

                <section className="app-section" aria-labelledby="app-mode">
                    <h2 id="app-mode" className="app-h2">
                        Mode
                    </h2>
                    <ModeChoice />
                    <p className="app-note">System follows your device.</p>
                </section>

                <section className="app-section" aria-labelledby="app-presets">
                    <h2 id="app-presets" className="app-h2">
                        Preset palettes
                    </h2>
                    <ul className="app-cards">
                        {[FITTMM, ...PRESETS].map((palette) => (
                            <PaletteCard
                                key={palette.id}
                                palette={palette}
                                theme={theme}
                                active={isActive(palette.id)}
                                locked={locked}
                                onApply={() => apply(palette.id)}
                            />
                        ))}
                    </ul>
                </section>

                <section className="app-section" aria-labelledby="app-saved">
                    <h2 id="app-saved" className="app-h2">
                        Your palettes
                    </h2>
                    {document.palettes.length === 0 ? <p className="app-note">No palettes saved yet.</p> : null}
                    {full ? (
                        <p className="app-note">
                            You can save {MAX_PALETTES} palettes. Delete one to add another.
                        </p>
                    ) : null}
                    {editing ? (
                        <PaletteEditor
                            key={editing === "new" ? "new" : editing.id}
                            palette={editing === "new" ? blank() : editing}
                            startMode={theme}
                            onSave={savePalette}
                            onCancel={() => setEditing(null)}
                        />
                    ) : (
                        <p>
                            <button
                                type="button"
                                className="f-btn f-btn--primary"
                                disabled={locked || full}
                                onClick={() => setEditing("new")}
                            >
                                New palette
                            </button>
                        </p>
                    )}
                    <ul className="app-cards">
                        {document.palettes.map((palette) => (
                            <PaletteCard
                                key={palette.id}
                                palette={palette}
                                theme={theme}
                                active={isActive(palette.id)}
                                locked={locked}
                                onApply={() => apply(palette.id)}
                            >
                                <button
                                    type="button"
                                    className="f-link"
                                    aria-label={`Edit ${palette.name}`}
                                    disabled={locked}
                                    onClick={() => setEditing(palette)}
                                >
                                    Edit
                                </button>
                                <button
                                    type="button"
                                    className="f-link"
                                    aria-label={`Rename ${palette.name}`}
                                    disabled={locked}
                                    onClick={() => setRenaming(palette.id)}
                                >
                                    Rename
                                </button>
                                <button
                                    type="button"
                                    className="f-link"
                                    aria-label={`Duplicate ${palette.name}`}
                                    disabled={locked || full}
                                    onClick={() => update((doc) => duplicatePalette(doc, palette.id, now()))}
                                >
                                    Duplicate
                                </button>
                                <button
                                    type="button"
                                    className="f-link"
                                    aria-label={`Delete ${palette.name}`}
                                    disabled={locked}
                                    onClick={() => setAsking(palette)}
                                >
                                    Delete
                                </button>
                                {renaming === palette.id ? (
                                    <RenameForm
                                        name={palette.name}
                                        onCancel={() => setRenaming(null)}
                                        onSave={(name) => {
                                            update((doc) => updatePalette(doc, palette.id, { name }, now()));
                                            setRenaming(null);
                                        }}
                                    />
                                ) : null}
                            </PaletteCard>
                        ))}
                    </ul>
                </section>

                <section className="app-section">
                    <button type="button" className="f-btn f-btn--quiet" disabled={locked} onClick={() => setAsking("restore")}>
                        Restore defaults
                    </button>
                </section>
            </main>

            {asking === "restore" ? (
                <ConfirmDialog
                    title="Restore defaults?"
                    confirmLabel="Restore"
                    onCancel={close}
                    onConfirm={() => {
                        update((doc) => restoreDefaults(doc, now()));
                        close();
                    }}
                >
                    <p>This switches to System mode and the FITTMM palette. Your saved palettes are kept.</p>
                </ConfirmDialog>
            ) : asking ? (
                <ConfirmDialog
                    title="Delete palette?"
                    confirmLabel="Delete palette"
                    onCancel={close}
                    onConfirm={() => {
                        update((doc) => deletePalette(doc, asking.id, now()));
                        close();
                    }}
                    danger
                >
                    <p>{asking.name} will be deleted on all your devices. This can't be undone.</p>
                </ConfirmDialog>
            ) : null}
        </div>
    );
}

export default Appearance;
