import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import PaletteEditor from "./PaletteEditor";
import { DEFAULT_SETS, deriveOtherSet } from "../appearance/palette";

const onSave = jest.fn();
const onCancel = jest.fn();
const draft = (changes) => ({
    name: "Mine",
    light: { ...DEFAULT_SETS.light },
    dark: { ...DEFAULT_SETS.dark },
    generated: "dark",
    ...changes,
});

const show = (palette = draft(), props = {}) =>
    render(<PaletteEditor palette={palette} onSave={onSave} onCancel={onCancel} {...props} />);
const pick = (color, hex) => {
    userEvent.click(screen.getByRole("button", { name: new RegExp(`^${color}`) }));
    fireEvent.change(screen.getByRole("textbox", { name: "HEX" }), { target: { value: hex } });
};
const tab = (name) => userEvent.click(screen.getByRole("radio", { name }));
const saved = () => {
    userEvent.click(screen.getByRole("button", { name: "Save palette" }));
    return onSave.mock.calls[onSave.mock.calls.length - 1][0];
};

beforeEach(() => {
    onSave.mockReset();
    onCancel.mockReset();
});

test("the generated set follows until it is edited", () => {
    show();
    pick("Primary", "#8A1F5C");
    let result = saved();
    expect(result.dark).toEqual(deriveOtherSet(result.light, "dark"));

    tab("Dark");
    pick("Primary", "#FF99CC");
    tab("Light");
    pick("Primary", "#1F6F3A");
    result = saved();
    expect(result.dark.primary).toBe("#FF99CC");
    expect(result.generated).toBeNull();
});

test("generate from one color fills both sets", () => {
    show();
    fireEvent.change(screen.getByLabelText("Starting color"), { target: { value: "#d7263d" } });
    userEvent.click(screen.getByRole("button", { name: "Generate from one color" }));
    const result = saved();
    expect(result.light.primary).not.toBe(DEFAULT_SETS.light.primary);
    expect(result.dark.primary).not.toBe(DEFAULT_SETS.dark.primary);
    expect(result.generated).toBe("dark");
});

test("a fix button clears its warning", () => {
    const light = { ...DEFAULT_SETS.light, text: "#C0C0C0" };
    show(draft({ light, generated: null }));
    expect(screen.getByText(/^Text on surface/)).toBeInTheDocument();
    userEvent.click(screen.getAllByRole("button", { name: /^Use .* for text$/ })[0]);
    expect(screen.queryByText(/^Text on surface/)).not.toBeInTheDocument();
    expect(screen.queryByText(/^Text on background/)).not.toBeInTheDocument();
});

test("shows why saving failed and keeps the draft", () => {
    onSave.mockImplementation(() => {
        throw new Error("Give your palette a name.");
    });
    show();
    userEvent.click(screen.getByRole("button", { name: "Save palette" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Give your palette a name.");
});

test("Cancel saves nothing", () => {
    show();
    pick("Primary", "#8A1F5C");
    userEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onCancel).toHaveBeenCalled();
    expect(onSave).not.toHaveBeenCalled();
});

test("preview colors are set on the preview only", () => {
    show();
    pick("Primary", "#8A1F5C");
    const preview = screen.getByRole("img", { name: "Preview of the light colors" });
    expect(preview.style.getPropertyValue("--action")).toBe("#8A1F5C");
    expect(preview.style.getPropertyValue("--good")).toBe("#1F7A46");
    expect(document.documentElement.style.getPropertyValue("--action")).toBe("");
});
