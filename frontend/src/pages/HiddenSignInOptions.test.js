// The live site only has Google and email sign-in for now, so I want to make
// sure the Apple button and the reset-by-text tab don't show up by default.
// AuthPages.test.js turns them on to test how they work.
import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import Signup from "./Signup";
import ForgotPassword from "./ForgotPassword";

jest.mock("react-router-dom", () => ({
    ...jest.requireActual("react-router-dom"),
    useNavigate: () => jest.fn(),
}));

test("TC-F36: sign-up shows Google but not Apple by default", () => {
    render(
        <MemoryRouter>
            <Signup />
        </MemoryRouter>
    );
    expect(screen.getByRole("button", { name: "Continue with Google" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Continue with Apple" })).not.toBeInTheDocument();
});

test("TC-F37: password reset only offers the email link by default", () => {
    render(
        <MemoryRouter>
            <ForgotPassword />
        </MemoryRouter>
    );
    expect(screen.getByRole("button", { name: "Email me a reset link" })).toBeInTheDocument();
    // Since texting a code needs the paid Firebase plan, the tab shouldn't be there
    expect(screen.queryByRole("tab", { name: "Text message" })).not.toBeInTheDocument();
});
