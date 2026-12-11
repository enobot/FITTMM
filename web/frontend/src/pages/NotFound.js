import React from "react";
import { Link } from "react-router-dom";
import { AuthLayout } from "../auth/AuthLayout";

// GitHub Pages sends every unknown address to my app (through 404.html), so
// without this page a typo in the URL would show React Router's error screen.
// I reuse the sign-in layout because it works whether or not you're logged in.
function NotFound() {
    return (
        <AuthLayout>
            <h1>Page not found</h1>
            <p className="auth-lede">That page doesn't exist. It may have moved, or the address has a typo.</p>
            {/* If they aren't signed in, the homepage sends them to log in first */}
            <Link to="/homepage" className="f-btn f-btn--primary f-btn--block">
                Go to the homepage
            </Link>
        </AuthLayout>
    );
}

export default NotFound;
