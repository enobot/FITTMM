import { render, screen } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import NotFound from "./NotFound";

// I set up the router the same way App.js does, then go to an address that
// doesn't exist to make sure my page shows up instead of the router's error.
test("TC-F38: an unknown address shows the page-not-found screen", () => {
    const router = createMemoryRouter(
        [
            { path: "/homepage", element: <p>Home</p> },
            { path: "*", element: <NotFound /> },
        ],
        { initialEntries: ["/this-page-does-not-exist"] }
    );
    render(<RouterProvider router={router} />);
    expect(screen.getByRole("heading", { name: "Page not found" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Go to the homepage" })).toHaveAttribute("href", "/homepage");
});
