/**
 * How this build stores accounts and data.
 *
 * - "server" (default): Firebase Authentication for sign-in and the FastAPI
 *   backend for data, shared with the Android app.
 * - "standalone": everything stays in this browser (localStorage). No server,
 *   no Firebase project. Used for the GitHub Pages site.
 *
 * Set REACT_APP_STORAGE=standalone at build time to choose standalone.
 */
export const STANDALONE = (process.env.REACT_APP_STORAGE || "").trim().toLowerCase() === "standalone";

/** Features that need Firebase or the server, so they're hidden in standalone builds. */
export const FEATURES = {
  socialSignIn: !STANDALONE,
  emailVerification: !STANDALONE,
  emailPasswordReset: !STANDALONE,
  recoveryPhone: !STANDALONE,
  androidSync: !STANDALONE,
};

/** Path to a file in public/, correct when the site is served from a sub-path. */
export function publicPath(path) {
  const base = (process.env.PUBLIC_URL || "").replace(/\/$/, "");
  return `${base}/${String(path).replace(/^\//, "")}`;
}
