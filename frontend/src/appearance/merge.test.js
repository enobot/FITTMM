import { addPalette, DEFAULT_ID, deletePalette, emptyDocument, setActive, setMode, updatePalette } from "./document";
import { mergeDocuments } from "./merge";

const SET = { primary: "#1F4FBF", secondary: "#18212B", accent: "#1F4FBF", background: "#E8EBED", surface: "#F8F9FA", text: "#18212B" };
const T1 = "2026-12-10T01:00:00Z";
const T2 = "2026-12-10T02:00:00Z";
const T3 = "2026-12-10T03:00:00Z";
const T4 = "2026-12-10T04:00:00Z";
const make = (doc, name, now = T1) => addPalette(doc, { name, light: SET, dark: SET, generated: null }, now);
const names = (doc) => doc.palettes.map((p) => p.name).sort();

test("merge keeps palettes added on both devices", () => {
    const { document, overwritten } = mergeDocuments(make(emptyDocument(), "Phone"), make(emptyDocument(), "Laptop"), T1);
    expect(names(document)).toEqual(["Laptop", "Phone"]);
    expect(overwritten).toEqual([]);
});

test("merge lets a later deletion win over an older edit", () => {
    const base = make(emptyDocument(), "Old");
    const { id } = base.palettes[0];
    const edited = updatePalette(base, id, { name: "Edited" }, T2);
    const deleted = deletePalette(base, id, T3);
    expect(mergeDocuments(edited, deleted, T1).document.palettes).toEqual([]);
    expect(mergeDocuments(deleted, edited, T1).document.palettes).toEqual([]);
    const editedAfter = updatePalette(base, id, { name: "Edited" }, T4);
    expect(names(mergeDocuments(editedAfter, deleted, T1).document)).toEqual(["Edited"]);
});

test("merge reports the palette whose older edit lost", () => {
    const base = make(emptyDocument(), "Base");
    const { id } = base.palettes[0];
    const mine = updatePalette(base, id, { name: "Mine" }, T2);
    const theirs = updatePalette(base, id, { name: "Theirs" }, T3);
    const result = mergeDocuments(mine, theirs, T1);
    expect(names(result.document)).toEqual(["Theirs"]);
    expect(result.overwritten).toEqual(["Mine"]);
    expect(mergeDocuments(base, theirs, T1).overwritten).toEqual([]);
});

test("merge drops copies older than a data reset", () => {
    let local = make(emptyDocument(), "Before", T1);
    local = setMode(local, "dark", T1);
    local = make(local, "After", T3);
    const remote = { ...emptyDocument(), resetAt: T2 };
    const { document } = mergeDocuments(local, remote, T1);
    expect(names(document)).toEqual(["After"]);
    expect(document.mode).toBe("system");
    expect(document.resetAt).toBe(T2);
});

test("an untouched browser never overrides the account's mode", () => {
    const remote = setMode(emptyDocument(), "light", T1);
    expect(mergeDocuments(emptyDocument("dark"), remote, null).document.mode).toBe("light");
});

test("the newer settings win and a missing active palette falls back", () => {
    const base = make(emptyDocument(), "Gone");
    const { id } = base.palettes[0];
    const local = setActive(base, id, T4);
    const remote = deletePalette(base, id, T3);
    expect(mergeDocuments(local, remote, T1).document.activePaletteId).toBe(DEFAULT_ID);
});
