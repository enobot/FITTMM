import React, { useEffect } from "react";
import { createBrowserRouter, RouterProvider } from "react-router-dom";
import Login from "./pages/Login";
import Homepage from "./pages/Homepage";
import Signup from "./pages/Signup";
import VerifyEmail from "./pages/VerifyEmail";
import ForgotPassword from "./pages/ForgotPassword";
import AuthAction from "./pages/AuthAction";
import Welcome from "./pages/Welcome";
import Settings from "./pages/Settings";
import Appearance from "./pages/Appearance";
import ExerciseLibrary from "./pages/ExerciseLibrary";
import ExerciseDetail from "./pages/ExerciseDetail";
import Volume from "./pages/Volume";
import NotFound from "./pages/NotFound";
import Stats from "./pages/Stats";
import CreateAPlan from "./components/CreateAPlan";
import ListOfExercises from "./components/ListOfExercises";
import DoubleCheck from "./components/DoubleCheck";
import DoneCreating from "./components/DoneCreating";
import RecordWorkout from "./components/RecordWorkout";
import RecommendWorkout from "./components/RecommendWorkout";
import { AuthProvider, RequireAuth, useAuth } from "./auth/AuthContext";
import { recordVisit } from "./api/statsApi";

const signedIn = (element) => <RequireAuth>{element}</RequireAuth>;

const router = createBrowserRouter([
  { path: "/", element: <Login /> },
  { path: "/signup", element: <Signup /> },
  { path: "/forgot-password", element: <ForgotPassword /> },
  { path: "/verify-email", element: <VerifyEmail /> },
  { path: "/auth/action", element: <AuthAction /> },
  { path: "/welcome", element: signedIn(<Welcome />) },
  { path: "/homepage", element: signedIn(<Homepage />) },
  { path: "/settings", element: signedIn(<Settings />) },
  { path: "/settings/appearance", element: signedIn(<Appearance />) },
  { path: "/exercises", element: signedIn(<ExerciseLibrary />) },
  { path: "/exercises/:id", element: signedIn(<ExerciseDetail />) },
  { path: "/volume", element: signedIn(<Volume />) },
  { path: "/recordWorkout", element: signedIn(<RecordWorkout />) },
  { path: "/plan/new", element: signedIn(<CreateAPlan />) },
  { path: "/plan/recommend", element: signedIn(<RecommendWorkout />) },
  { path: "/listOfExercises", element: signedIn(<ListOfExercises />) },
  { path: "/doublecheck", element: signedIn(<DoubleCheck />) },
  { path: "/doneCreating", element: signedIn(<DoneCreating />) },
  { path: "/stats", element: signedIn(<Stats />) },
  // Anything else gets my own "page not found" instead of the router's error screen
  { path: "*", element: <NotFound /> },
], {
  // GitHub Pages serves my site from /FITTMM/, so I tell the router to start there.
  // When I run it locally PUBLIC_URL is empty and this is just "/".
  basename: (process.env.PUBLIC_URL || "").replace(/\/$/, "") || "/",
});

// Tells the API the site was opened, once a day, after Firebase says whether someone is signed in
function VisitCounter() {
  const { ready, user } = useAuth();
  const signedIn = Boolean(user);
  useEffect(() => {
    if (ready) recordVisit(signedIn);
  }, [ready, signedIn]);
  return null;
}

function App() {
  return (
    <AuthProvider>
      <VisitCounter />
      <RouterProvider router={router} />
    </AuthProvider>
  );
}

export default App;
