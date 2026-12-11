import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import ColorPicker from "./ColorPicker";

const onChange = jest.fn();

// The test environment has no PointerEvent, and without it the position is lost
beforeAll(() => {
    window.PointerEvent = window.PointerEvent || window.MouseEvent;
});

function Held({ start }) {
    const [value, setValue] = useState(start);
    return (
        <ColorPicker
            label="Primary"
            value={value}
            onChange={(next) => {
                onChange(next);
                setValue(next);
            }}
        />
    );
}

const hex = () => screen.getByRole("textbox", { name: "HEX" });
const channel = (name) => screen.getByRole("textbox", { name });
const slider = (name) => screen.getByRole("slider", { name });

beforeEach(() => onChange.mockClear());

test("HEX and RGB stay in step", () => {
    render(<Held start="#000000" />);
    userEvent.clear(hex());
    userEvent.type(hex(), "#1f4fbf");
    expect(onChange).toHaveBeenLastCalledWith("#1F4FBF");
    expect(channel("Red")).toHaveValue("31");
    expect(channel("Blue")).toHaveValue("191");

    userEvent.clear(channel("Red"));
    userEvent.type(channel("Red"), "255");
    expect(hex()).toHaveValue("#FF4FBF");
});

test.each([
    ["HEX", "#12"],
    ["Red", "300"],
    ["Red", ""],
])("a %s of '%s' keeps the text and changes nothing", (name, text) => {
    render(<Held start="#000000" />);
    const field = screen.getByRole("textbox", { name });
    fireEvent.change(field, { target: { value: text } });
    expect(field).toHaveValue(text);
    expect(field).toHaveAttribute("aria-invalid", "true");
    expect(onChange).not.toHaveBeenCalled();
});

test("sliders change the color, and a gray keeps the chosen hue", () => {
    render(<Held start="#FF0000" />);
    fireEvent.change(slider("Hue"), { target: { value: "240" } });
    expect(onChange).toHaveBeenLastCalledWith("#0000FF");
    fireEvent.change(slider("Saturation"), { target: { value: "0" } });
    expect(onChange).toHaveBeenLastCalledWith("#808080");
    expect(slider("Hue")).toHaveValue("240");
});

test("swatches set the color", () => {
    render(<Held start="#000000" />);
    userEvent.click(screen.getByRole("button", { name: "Use #F2B705" }));
    expect(hex()).toHaveValue("#F2B705");
});

test("the wheel picks hue by angle and saturation by radius", () => {
    render(<Held start="#FF0000" />);
    const wheel = screen.getByTestId("color-wheel");
    wheel.getBoundingClientRect = () => ({ left: 0, top: 0, width: 200, height: 200 });
    // The right-hand edge is a quarter turn clockwise from red at the top
    fireEvent.pointerDown(wheel, { clientX: 200, clientY: 100, buttons: 1 });
    expect(onChange).toHaveBeenLastCalledWith("#80FF00");
});
