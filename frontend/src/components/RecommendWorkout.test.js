import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import RecommendWorkout from "./RecommendWorkout";
import DoubleCheck from "./DoubleCheck";
import { savePlan, buildPlanCreatePayload } from "../api/workoutApi";

jest.mock("./TopNav", () => () => null);
jest.mock("../hooks/useExerciseCatalog", () => ({
  nameKey: (n) => n.toLowerCase(),
  useExerciseCatalog: () => ({ byName: new Map() }),
}));
jest.mock("../api/workoutApi", () => ({
  savePlan: jest.fn(),
  buildPlanCreatePayload: jest.fn(),
}));

// Create React App resets mocks before each test, so set them up here
beforeEach(() => {
  savePlan.mockResolvedValue({});
  buildPlanCreatePayload.mockImplementation((selections, meta, targets) =>
    Promise.resolve({ selections, meta, targets })
  );
});

test("a suggestion can be swapped, trimmed, edited and saved to the schedule", async () => {
  render(
    <MemoryRouter initialEntries={["/plan/recommend"]}>
      <Routes>
        <Route path="/plan/recommend" element={<RecommendWorkout />} />
        <Route path="/doublecheck" element={<DoubleCheck />} />
        <Route path="/doneCreating" element={<p>saved</p>} />
      </Routes>
    </MemoryRouter>
  );

  fireEvent.click(screen.getByRole("checkbox", { name: "Glutes" }));
  fireEvent.click(screen.getByRole("button", { name: "Suggest a plan" }));

  expect(screen.getByRole("link", { name: /position stand/i }).getAttribute("href")).toMatch(/^https:/);

  fireEvent.change(screen.getByLabelText("Swap Barbell Hip Thrust on Monday"), {
    target: { value: "Barbell Step Ups" },
  });
  fireEvent.change(screen.getByLabelText("Sets for Barbell Step Ups on Monday"), { target: { value: "3" } });
  const dropped = screen.getAllByRole("checkbox", { name: /^Keep .* on Monday$/ })[1];
  const droppedName = dropped.getAttribute("aria-label").replace(/^Keep (.*) on Monday$/, "$1");
  fireEvent.click(dropped);

  fireEvent.click(screen.getByRole("button", { name: "Review and save" }));
  fireEvent.click(screen.getByRole("button", { name: "LOOKS GOOD!" }));
  await screen.findByText("saved");

  const saved = savePlan.mock.calls[0][0];
  expect(saved.selections.Monday).toContain("Barbell Step Ups");
  expect(saved.selections.Monday).not.toContain("Barbell Hip Thrust");
  expect(saved.selections.Monday).not.toContain(droppedName);
  expect(String(saved.targets.Monday["Barbell Step Ups"].sets)).toBe("3");
  expect(saved.meta.planName).toBe("Muscle growth · Full body");
});
