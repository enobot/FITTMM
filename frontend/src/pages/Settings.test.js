import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import Settings from "./Settings";
import { getState, initTheme } from "../theme";

jest.mock("../components/TopNav", () => () => null);
jest.mock("../api/accountApi", () => ({
    getProfile: () => new Promise(() => {}),
    listWeights: () => Promise.resolve([]),
    localDateString: () => "2026-01-01",
}));
jest.mock("../api/statsApi", () => ({ getVisitCounts: () => Promise.reject(new Error("no")) }));

beforeEach(() => {
    localStorage.clear();
    initTheme();
});

test("Settings offers System, Light and Dark and links to Appearance", () => {
    render(<MemoryRouter><Settings /></MemoryRouter>);
    expect(screen.getByRole("radio", { name: "System" })).toHaveAttribute("aria-checked", "true");
    userEvent.click(screen.getByRole("radio", { name: "Dark" }));
    expect(getState().mode).toBe("dark");
    expect(screen.getByRole("link", { name: "Palettes and colors" })).toHaveAttribute("href", "/settings/appearance");
});
