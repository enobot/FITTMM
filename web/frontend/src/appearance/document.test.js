import {
    addPalette, DEFAULT_ID, deletePalette, duplicatePalette, emptyDocument, EPOCH,
    parseDocument, restoreDefaults, setActive, setMode, updatePalette,
} from "./document";

const SET = { primary: "#1F4FBF", secondary: "#18212B", accent: "#1F4FBF", background: "#E8EBED", surface: "#F8F9FA", text: "#18212B" };
const NOW = "2026-12-10T10:00:00Z";
const LATER = "2026-12-10T11:00:00Z";
const palette = (name = "Morning run") => ({ name, light: SET, dark: SET, generated: null });

test("rejects bad JSON and non-hex colors", () => {
    expect(parseDocument("{nope").status).toBe("invalid");
    expect(parseDocument("null").status).toBe("invalid");
    const doc = addPalette(emptyDocument(), palette(), NOW);
    doc.palettes[0] = { ...doc.palettes[0], light: { ...SET, primary: "red;}" } };
    const result = parseDocument(JSON.stringify(doc));
    expect(result.status).toBe("invalid");
    expect(result.document).toEqual(emptyDocument());
});

test("a saved document reads back unchanged", () => {
    const doc = setActive(addPalette(emptyDocument("dark"), palette(), NOW), DEFAULT_ID, NOW);
    expect(parseDocument(JSON.stringify(doc))).toEqual({ status: "ok", document: doc });
});

test("leaves a newer version alone", () => {
    expect(parseDocument({ schemaVersion: 2, anything: true }).status).toBe("newer");
});

test("refuses a 21st palette and a 41 character name", () => {
    let doc = emptyDocument();
    for (let i = 0; i < 20; i += 1) doc = addPalette(doc, palette(`P${i}`), NOW);
    expect(() => addPalette(doc, palette(), NOW)).toThrow(/20/);
    expect(() => duplicatePalette(doc, doc.palettes[0].id, NOW)).toThrow(/20/);
    expect(() => addPalette(emptyDocument(), palette("x".repeat(41)), NOW)).toThrow(/40/);
    expect(() => addPalette(emptyDocument(), palette("   "), NOW)).toThrow(/name/i);
});

test("editing renames and stamps the palette", () => {
    const doc = addPalette(emptyDocument(), palette(), NOW);
    const edited = updatePalette(doc, doc.palettes[0].id, { name: " Evening " }, LATER);
    expect(edited.palettes[0]).toMatchObject({ name: "Evening", updatedAt: LATER });
    expect(doc.palettes[0].name).toBe("Morning run");
});

test("deleting the active palette selects the default", () => {
    let doc = addPalette(emptyDocument(), palette(), NOW);
    const { id } = doc.palettes[0];
    doc = deletePalette(setActive(doc, id, NOW), id, LATER);
    expect(doc.palettes).toEqual([]);
    expect(doc.activePaletteId).toBe(DEFAULT_ID);
    expect(doc.settingsUpdatedAt).toBe(LATER);
    expect(doc.deletedPalettes).toEqual([{ id, deletedAt: LATER }]);
});

test("duplicate gets a new id and a name within 40 characters", () => {
    const doc = addPalette(emptyDocument(), palette("y".repeat(40)), NOW);
    const copied = duplicatePalette(doc, doc.palettes[0].id, LATER);
    expect(copied.palettes[1].id).not.toBe(copied.palettes[0].id);
    expect(copied.palettes[1].id).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(copied.palettes[1].name.length).toBeLessThanOrEqual(40);
});

test("restore defaults keeps saved palettes", () => {
    let doc = addPalette(emptyDocument(), palette(), NOW);
    doc = restoreDefaults(setMode(setActive(doc, doc.palettes[0].id, NOW), "dark", NOW), LATER);
    expect(doc).toMatchObject({ mode: "system", activePaletteId: DEFAULT_ID, settingsUpdatedAt: LATER });
    expect(doc.palettes).toHaveLength(1);
    expect(emptyDocument().settingsUpdatedAt).toBe(EPOCH);
});
