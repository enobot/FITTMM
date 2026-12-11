// Settings for my end-to-end tests. The GitHub Actions workflow starts MySQL,
// the API, the Firebase Auth emulator and the built website before this runs.
const { defineConfig } = require("@playwright/test");

module.exports = defineConfig({
    testDir: "./tests",
    // The tests build on each other (sign up, then plan, then record), so I run them in order
    workers: 1,
    fullyParallel: false,
    timeout: 120000,
    expect: { timeout: 20000 },
    retries: 0,
    // On GitHub I also want failures to show up as annotations on the run,
    // so I can read the exact error without downloading the logs
    reporter: process.env.CI
        ? [["github"], ["list"], ["html", { open: "never" }]]
        : [["list"], ["html", { open: "never" }]],
    use: {
        baseURL: process.env.SITE_URL || "http://127.0.0.1:4173/FITTMM/",
        screenshot: "on",
        trace: "retain-on-failure",
    },
});
