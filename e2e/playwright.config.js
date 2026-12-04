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
    reporter: [["list"], ["html", { open: "never" }]],
    use: {
        baseURL: process.env.SITE_URL || "http://127.0.0.1:4173/FITMM/",
        screenshot: "on",
        trace: "retain-on-failure",
    },
});
