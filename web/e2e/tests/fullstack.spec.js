// End-to-end tests for the whole web app: the built React site, the FastAPI
// API in its Docker image, MySQL, and the Firebase Auth emulator standing in
// for Google and email sign-in. The GitHub Actions workflow starts all of them.
const { test, expect } = require("@playwright/test");

const emulatorUrl = process.env.AUTH_EMULATOR_URL || "http://127.0.0.1:9099";
const apiUrl = process.env.API_URL || "http://127.0.0.1:8000";
const projectId = "demo-fittmm";

// I give every run its own email so a re-run never hits "email already in use"
const runId = Date.now();
const emailUser = {
    firstName: "Ana",
    lastName: "Lopez",
    email: `ana.${runId}@example.com`,
    password: "Squat2026x",
};

// The workflow gives the API this address in STATS_ADMIN_EMAILS, so only this
// account may see the visitor counts
const siteOwnerEmail = "site.owner@example.com";

// The emulator keeps every email it would have sent. I find the verification
// email for this address and open its link, which is what clicking it would do.
async function verifyEmailThroughEmulator(request, email) {
    const response = await request.get(`${emulatorUrl}/emulator/v1/projects/${projectId}/oobCodes`);
    expect(response.ok()).toBeTruthy();
    const { oobCodes } = await response.json();
    const code = oobCodes.find((c) => c.email === email && c.requestType === "VERIFY_EMAIL");
    expect(code, `no verification email for ${email}`).toBeTruthy();
    // The link verifies the email and then redirects back to my site. I stop at the
    // emulator's answer, because my site answers deep links with a 404 status (the
    // GitHub Pages trick) even though the page itself loads fine.
    const clicked = await request.get(code.oobLink, { maxRedirects: 0 });
    expect(clicked.status()).toBeLessThan(400);
}

// Each exercise on the record page is its own card, so I find the card by its name
function exerciseCard(page, name) {
    return page.locator("article", { has: page.getByRole("heading", { name, exact: true }) });
}

// The emulator shows a stand-in Google page in a popup where I make up an account.
// Sometimes my click lands before that page's script is ready and nothing
// happens, so I wait for it to settle and click again if the form doesn't show.
async function signInWithGoogle(page, email, displayName) {
    const popupPromise = page.waitForEvent("popup");
    await page.getByRole("button", { name: "Continue with Google" }).click();
    const popup = await popupPromise;
    await popup.waitForLoadState("networkidle");
    const emailBox = popup.getByLabel("Email", { exact: true });
    for (let attempt = 1; attempt <= 3 && !(await emailBox.isVisible()); attempt += 1) {
        await popup.getByText("Add new account").click();
        await emailBox.waitFor({ state: "visible", timeout: 5000 }).catch(() => {});
    }
    await emailBox.fill(email);
    await popup.getByLabel("Display name").fill(displayName);
    await popup.getByRole("button", { name: /Sign in with Google\.com/ }).click();
}

async function addSet(page, exerciseName, reps, weight) {
    const card = exerciseCard(page, exerciseName);
    await card.getByLabel("Reps").fill(String(reps));
    await card.getByLabel("Weight in lbs").fill(String(weight));
    await card.getByRole("button", { name: "Add set" }).click();
    await expect(card.getByText(`${reps} @ ${weight} lbs`)).toBeVisible();
}

test("the API refuses requests without a sign-in token", async ({ request }) => {
    const health = await request.get(`${apiUrl}/health`);
    expect(health.ok()).toBeTruthy();
    const profile = await request.get(`${apiUrl}/profile`);
    expect([401, 403]).toContain(profile.status());
});

test("email sign-up, a weekly plan and a workout, saved through the API", async ({ page, request }) => {
    // Sign up
    await page.goto("signup");
    await page.getByPlaceholder("First Name").fill(emailUser.firstName);
    await page.getByPlaceholder("Last Name").fill(emailUser.lastName);
    await page.getByPlaceholder("Birthday").fill("1999-04-12");
    await page.getByPlaceholder("Email").fill(emailUser.email);
    await page.getByPlaceholder("Password", { exact: true }).fill(emailUser.password);
    await page.getByPlaceholder("Re-enter password").fill(emailUser.password);
    await page.getByRole("button", { name: "Sign up" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/verify-email$/);

    // The verify page checks every few seconds, so after the link is opened it moves on by itself
    await verifyEmailThroughEmulator(request, emailUser.email);
    await expect(page).toHaveURL(/\/FITTMM\/welcome$/, { timeout: 30000 });

    // Welcome step: height and weight
    await page.getByLabel("Feet").fill("5");
    await page.getByLabel("Inches").fill("10");
    await page.getByLabel("Current weight (lb)").fill("180");
    await page.getByRole("button", { name: "Save and continue" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);
    await expect(page.getByRole("heading", { name: `Hi, ${emailUser.firstName}` })).toBeVisible();

    // Build a plan for today, so the record page has exercises to log
    const today = await page.evaluate(() => new Date().toLocaleDateString("en-US", { weekday: "long" }));
    await page.getByRole("link", { name: "Build your plan" }).click();
    await page.getByRole("checkbox", { name: today }).check();
    await page.getByRole("button", { name: "Continue" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/listOfExercises$/);
    await expect(page.getByLabel("Day to choose exercises for")).toHaveValue(today);
    await page.getByRole("button", { name: "Squats", exact: true }).click();
    await page.getByRole("button", { name: "Romanian Deadlift", exact: true }).click();
    await page.getByRole("button", { name: "CONTINUE" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/doublecheck$/);
    await page.getByRole("button", { name: "LOOKS GOOD!" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/doneCreating$/);
    await page.getByRole("button", { name: "Let's go!" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);

    // Record today's workout from the top bar
    await page.getByRole("link", { name: "Record workout" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/recordWorkout$/);
    await expect(page.getByRole("navigation", { name: "Main" })).toBeVisible();
    await expect(page.getByRole("heading", { name: "Record today's workout" })).toBeVisible();
    await addSet(page, "Squats", 5, 135);
    await addSet(page, "Squats", 5, 155);
    await addSet(page, "Romanian Deadlift", 8, 95);
    await page.getByRole("button", { name: "Done!" }).click();

    // 5 x 135 + 5 x 155 + 8 x 95 = 2,210 lb
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);
    await expect(page.getByText("2,210").first()).toBeVisible();
    await page.goto("volume");
    await expect(page.getByText("2,210").first()).toBeVisible();

    // A reload keeps me signed in, and the data comes back from the database
    await page.reload();
    // exact, because the chart titles ("Volume per week (lb)") are headings too
    await expect(page.getByRole("heading", { name: "Volume", exact: true })).toBeVisible();
    await expect(page.getByText("2,210").first()).toBeVisible();

    // Log out, then log back in with the same email and password
    await page.getByRole("button", { name: "Account menu" }).click();
    await page.getByRole("menuitem", { name: "Log out" }).click();
    await expect(page.getByRole("heading", { name: "Log in" })).toBeVisible();
    await page.getByPlaceholder("Email").fill(emailUser.email);
    await page.getByPlaceholder("Password").fill(emailUser.password);
    await page.getByRole("button", { name: "Log in" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);
    await expect(page.getByText("2,210").first()).toBeVisible();
});

test("Google sign-in in a popup creates an account", async ({ page }) => {
    await page.goto("");
    await signInWithGoogle(page, `gwen.${runId}@example.com`, "Gwen Tester");

    // A brand-new account goes to the welcome step first
    await expect(page).toHaveURL(/\/FITTMM\/welcome$/, { timeout: 30000 });
    await page.getByRole("button", { name: "Skip for now" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);
    await expect(page.getByRole("heading", { name: "Hi, Gwen" })).toBeVisible();
});

test("the site owner sees how many browsers opened the website", async ({ page }) => {
    // Only this account is in STATS_ADMIN_EMAILS. The backend tests check that
    // every other account gets refused.
    await page.goto("");
    await signInWithGoogle(page, siteOwnerEmail, "Sam Owner");
    await expect(page).toHaveURL(/\/FITTMM\/welcome$/, { timeout: 30000 });
    await page.getByRole("button", { name: "Skip for now" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);

    // Settings shows the owner a link to the counts
    await page.goto("settings");
    await page.getByRole("link", { name: "See visitor counts" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/stats$/);
    await expect(page.getByRole("heading", { name: "Visitors", exact: true })).toBeVisible();

    // Every test with a page opened the site in its own fresh browser, this one
    // included, and the owner is signed in, so neither number can be zero
    const website = page.getByRole("row", { name: /^Website/ });
    await expect(website.getByRole("cell").first()).toHaveText(/^[1-9]/);
    await expect(website.getByRole("cell").last()).toHaveText(/^[1-9]/);
});

test("a saved palette follows the account to a second browser", async ({ page, browser, request }) => {
    const user = { email: `pal.${runId}@example.com`, password: "Squat2026x" };
    await page.goto("signup");
    await page.getByPlaceholder("First Name").fill("Pat");
    await page.getByPlaceholder("Last Name").fill("Lee");
    await page.getByPlaceholder("Birthday").fill("1999-04-12");
    await page.getByPlaceholder("Email").fill(user.email);
    await page.getByPlaceholder("Password", { exact: true }).fill(user.password);
    await page.getByPlaceholder("Re-enter password").fill(user.password);
    await page.getByRole("button", { name: "Sign up" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/verify-email$/);
    await verifyEmailThroughEmulator(request, user.email);
    await expect(page).toHaveURL(/\/FITTMM\/welcome$/, { timeout: 30000 });
    // A skipped welcome step comes back at the next sign-in, so I fill it in
    await page.getByLabel("Feet").fill("5");
    await page.getByLabel("Inches").fill("6");
    await page.getByLabel("Current weight (lb)").fill("150");
    await page.getByRole("button", { name: "Save and continue" }).click();
    await expect(page).toHaveURL(/\/FITTMM\/homepage$/);

    // Make a palette from one color, apply it and wait for the API to take it
    await page.goto("settings/appearance");
    await page.getByRole("button", { name: "New palette" }).click();
    await page.getByLabel("Palette name").fill("Morning run");
    await page.getByLabel("Starting color").fill("#d7263d");
    await page.getByRole("button", { name: "Generate from one color" }).click();
    const synced = page.waitForResponse((response) => {
        const sent = response.request();
        return sent.method() === "PUT" && response.url().endsWith("/appearance") && response.ok() &&
            sent.postDataJSON().document.activePaletteId !== "fittmm-default";
    });
    await page.getByRole("button", { name: "Save palette" }).click();
    await page.getByRole("button", { name: "Apply Morning run" }).click();
    await synced;
    const color = () => document.documentElement.style.getPropertyValue("--action");
    const chosen = await page.evaluate(color);
    expect(chosen).toMatch(/^#[0-9A-F]{6}$/);

    // A second browser starts with nothing saved, so the look can only come from the account
    const context = await browser.newContext({ baseURL: test.info().project.use.baseURL });
    const second = await context.newPage();
    await second.goto("");
    await second.getByPlaceholder("Email").fill(user.email);
    await second.getByPlaceholder("Password").fill(user.password);
    await second.getByRole("button", { name: "Log in" }).click();
    await expect(second).toHaveURL(/\/FITTMM\/homepage$/);
    await expect.poll(() => second.evaluate(color)).toBe(chosen);
    await context.close();
});

test("an unknown address shows the page-not-found screen", async ({ page }) => {
    await page.goto("this-page-does-not-exist");
    await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
});
