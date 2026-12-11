import { fireEvent, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { act } from "react";
import { MemoryRouter } from "react-router-dom";
import Appearance from "./Appearance";
import { addPalette, setActive } from "../appearance/document";
import { generatePalette } from "../appearance/palette";
import { getSyncStatus, subscribeSync } from "../appearance/sync";
import { getState, initTheme, replaceState, setUser, update } from "../theme";

jest.mock("../components/TopNav", () => () => null);
jest.mock("../appearance/sync", () => ({ getSyncStatus: jest.fn(), subscribeSync: jest.fn() }));

const NOW = "2026-01-01T00:00:00Z";
const idle = { status: "idle", overwritten: [] };

const save = (name, sets = generatePalette("#D7263D")) =>
    update((doc) => addPalette(doc, { name, ...sets }, NOW));
const doc = () => getState().document;
const names = () => doc().palettes.map((p) => p.name);
const show = () => render(<MemoryRouter><Appearance /></MemoryRouter>);
const button = (name) => screen.getByRole("button", { name });

beforeEach(() => {
    localStorage.clear();
    getSyncStatus.mockReturnValue(idle);
    subscribeSync.mockReturnValue(() => {});
    initTheme();
    setUser(null);
    setUser(7);
});

test("mode buttons change the page, and arrow keys move between them", () => {
    show();
    expect(screen.getByRole("radio", { name: "System" })).toHaveAttribute("aria-checked", "true");
    userEvent.click(screen.getByRole("radio", { name: "Dark" }));
    expect(document.documentElement.dataset.theme).toBe("dark");
    userEvent.keyboard("{arrowleft}");
    expect(doc().mode).toBe("light");
    expect(screen.getByRole("radio", { name: "Light" })).toHaveFocus();
});

test("says when nothing is saved yet", () => {
    show();
    expect(screen.getByText(/no palettes saved yet/i)).toBeInTheDocument();
});

test("apply, rename, duplicate and delete a palette", () => {
    save("Morning run");
    show();

    userEvent.click(button("Apply Morning run"));
    expect(doc().activePaletteId).toBe(doc().palettes[0].id);
    expect(document.documentElement.style.getPropertyValue("--action")).toBe(doc().palettes[0].light.primary);

    userEvent.click(button("Rename Morning run"));
    const field = screen.getByRole("textbox", { name: "New name" });
    userEvent.clear(field);
    userEvent.click(button("Save name"));
    expect(screen.getByRole("alert")).toHaveTextContent("Give your palette a name.");
    userEvent.type(field, "Leg day");
    userEvent.click(button("Save name"));
    expect(names()).toEqual(["Leg day"]);

    userEvent.click(button("Duplicate Leg day"));
    expect(names()).toEqual(["Leg day", "Leg day copy"]);

    userEvent.click(button("Delete Leg day"));
    userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete palette" }));
    expect(names()).toEqual(["Leg day copy"]);
    expect(document.documentElement.style.getPropertyValue("--action")).toBe("");
});

test("Delete and Restore defaults do nothing on Cancel", () => {
    save("Keep me");
    update((d) => setActive({ ...d, mode: "dark" }, d.palettes[0].id, NOW));
    const before = doc();
    show();
    for (const name of ["Delete Keep me", "Restore defaults"]) {
        userEvent.click(button(name));
        userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Cancel" }));
        expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
        expect(doc()).toBe(before);
    }
});

test("Restore defaults sets System and the FITTMM palette, keeping saved ones", () => {
    save("Keep me");
    update((d) => setActive({ ...d, mode: "dark" }, d.palettes[0].id, NOW));
    show();
    userEvent.click(button("Restore defaults"));
    userEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Restore" }));
    expect(doc()).toMatchObject({ mode: "system", activePaletteId: "fittmm-default" });
    expect(names()).toEqual(["Keep me"]);
});

test("Apply is disabled with a reason when body text can't be read", () => {
    const flat = {
        primary: "#000000", secondary: "#000000", accent: "#000000",
        background: "#000000", surface: "#000000", text: "#111111",
    };
    save("Unreadable", { light: flat, dark: flat });
    show();
    expect(button("Apply Unreadable")).toBeDisabled();
    expect(button("Apply Unreadable")).toHaveAccessibleDescription(/text is too hard to read/i);
});

test("at the limit, Duplicate is off and the page says why", () => {
    for (let i = 0; i < 20; i += 1) save(`P${i}`);
    show();
    expect(button("Duplicate P0")).toBeDisabled();
    expect(screen.getByText(/delete one to add another/i)).toBeInTheDocument();
});

test.each([
    ["offline", /sent when the connection/i],
    ["unavailable", /only in this browser for now/i],
    ["rejected", /did not accept/i],
])("shows a message when sync reports %s", (status, message) => {
    getSyncStatus.mockReturnValue({ status, overwritten: [] });
    show();
    expect(screen.getByText(message)).toBeInTheDocument();
});

test("names the palettes another device replaced", () => {
    getSyncStatus.mockReturnValue({ status: "saved", overwritten: ["Leg day"] });
    show();
    expect(screen.getByText(/another device/i)).toHaveTextContent("Leg day");
});

test("says when this browser could not save", () => {
    const spy = jest.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
        throw new Error("full");
    });
    save("Not stored");
    show();
    expect(screen.getByText(/this browser is not saving/i)).toBeInTheDocument();
    spy.mockRestore();
});

test("a newer saved format turns off palette changes", () => {
    save("Old one");
    show();
    act(() => replaceState({ ...getState().record, readOnly: true }));
    expect(screen.getByText(/newer version/i)).toBeInTheDocument();
    for (const name of ["Apply Old one", "Rename Old one", "Duplicate Old one", "Delete Old one", "Restore defaults"]) {
        expect(button(name)).toBeDisabled();
    }
});

// Without an account record a saved palette would silently disappear
test("palette changes are off until the account's settings load", () => {
    setUser(null);
    show();
    expect(screen.getByText(/haven't loaded yet/i)).toBeInTheDocument();
    expect(button("Restore defaults")).toBeDisabled();
});

test("every control has a name and can be reached with the keyboard", () => {
    save("Morning run");
    show();
    const controls = [...screen.getAllByRole("button"), ...screen.getAllByRole("link")];
    controls.forEach((control) => expect(control).toHaveAccessibleName());

    const reached = new Set();
    for (let i = 0; i < 30; i += 1) {
        userEvent.tab();
        reached.add(document.activeElement);
    }
    controls.filter((c) => !c.disabled).forEach((control) => expect(reached).toContain(control));

    button("Duplicate Morning run").focus();
    userEvent.keyboard("{enter}");
    expect(names()).toHaveLength(2);
});

test("a new palette is saved from the editor, then edited", () => {
    show();
    userEvent.click(button("New palette"));
    userEvent.type(screen.getByRole("textbox", { name: "Palette name" }), "Evening");
    userEvent.click(button("Save palette"));
    expect(names()).toEqual(["Evening"]);
    expect(screen.queryByRole("button", { name: "Save palette" })).not.toBeInTheDocument();

    userEvent.click(button("Edit Evening"));
    userEvent.type(screen.getByRole("textbox", { name: "Palette name" }), " run");
    userEvent.click(button("Save palette"));
    expect(names()).toEqual(["Evening run"]);
});

// Saving the palette on screen changes the page at once, so it must stay readable
test("the palette in use can't be saved with unreadable text", () => {
    save("Current");
    update((d) => setActive(d, d.palettes[0].id, NOW));
    show();
    const before = doc();
    userEvent.click(button("Edit Current"));
    userEvent.click(screen.getByRole("button", { name: /^Text/ }));
    fireEvent.change(screen.getByRole("textbox", { name: "HEX" }), {
        target: { value: doc().palettes[0].light.background },
    });
    userEvent.click(button("Save palette"));
    expect(screen.getByRole("alert")).toHaveTextContent(/in use/i);
    expect(doc()).toBe(before);
});

test("a palette removed on another device while being edited is saved again", () => {
    save("Shared");
    show();
    userEvent.click(button("Edit Shared"));
    act(() => update((d) => ({ ...d, palettes: [] })));
    userEvent.click(button("Save palette"));
    expect(names()).toEqual(["Shared"]);
});
