# Appearance and color palettes, phase 1: implementation plan

**Goal:** Light, Dark and System modes plus preset and custom palettes on the website, synced through the account.

**Architecture:** One versioned JSON appearance document per user. Plain modules in `frontend/src/appearance/` hold the color math, format, merge and sync. `theme.js` becomes the one store that applies the result as CSS variables. FastAPI stores the document with a revision number.

**Tech stack:** React 19, CRA/Jest, Testing Library, FastAPI, SQLAlchemy, Alembic, MySQL (SQLite in tests), Playwright. No new dependencies.

**Design:** [appearance-design.md](appearance-design.md). Read both.

## Global constraints

- The default look does not change. With `fittmm-default` active, no CSS variable is set from script.
- Colors are `#RRGGBB` only, checked before any of them reaches the page or the database.
- Limits: 20 saved palettes (server accepts 40 after a merge), names of 1 to 40 characters, 64 KB per document.
- Contrast: 4.5:1 for text, 3:1 for field and secondary button borders, focus rings and fills. Applying is blocked only when body text is under 3:1.
- Success, warning, error, plate and progress chart line colors are the same in every palette.
- New files use four-space indentation. Edits to two-space files keep two. Comments are first person and explain why.
- No AI references in code, comments, docs, branch names or commit messages.
- Work on branch `appearance` from FITMM `main`. Commits are local. Pushing and merging each need the owner's OK.

## Review focus

1. A damaged or hand-edited browser copy (bad JSON, `"red;}"` as a color): default look, no crash. (Task 2)
2. API missing, offline or failing during a save: local copy kept and still marked unsent. (Task 6)
3. An edit made while a save is in progress: sent afterwards, not marked as saved. (Task 6)
4. Signing out or switching accounts while a request is in progress: the answer is never written to the other account. (Task 6)
5. A half-typed HEX or out-of-range RGB value: the field keeps the text, the color does not change. (Task 8)

## Commands

- Web tests, from `frontend/`: `$env:CI='true'; npm test -- --watchAll=false` (add a file name to run one).
- Web build, from `frontend/`: `npm run build`
- API tests: this PC cannot load the Python packages, so `python -m pytest tests/ -v` runs in GitHub Actions (`tests.yml`, on every push). Task 5 is not done until that run passes.
- End to end: `e2e.yml` in GitHub Actions.

---

## Task 0: Separate copy and baseline

- [ ] `git fetch web`, then `git worktree add -b appearance .appearance-wt web/main`. All later paths are inside `.appearance-wt`. Leave the main folder's uncommitted files alone.
- [ ] Copy `docs/appearance-design.md` and `docs/appearance-plan.md` into it.
- [ ] `npm ci --legacy-peer-deps` in `frontend/`, then run the web tests and build. Record the counts. Stop if anything fails.
- [ ] Take screenshots of Home, Settings, Volume and Record in light and dark for the later comparison.
- [ ] Commit the two documents.

## Task 1: Color math

**Files:** create `frontend/src/appearance/color.js`, `color.test.js`.

**Produces:**
- `isHexColor(value) -> boolean`
- `hexToRgb(hex) -> {r, g, b}`, `rgbToHex({r, g, b}) -> "#RRGGBB"` (null when a channel is not a whole number from 0 to 255)
- `hexToOklch(hex) -> {l, c, h}`, `oklchToHex({l, c, h}) -> hex` (lower chroma until it fits sRGB)
- `contrastRatio(a, b) -> number`
- `nearestPassing(color, against: string[], minimum) -> hex | null` (move lightness only, in both directions, take the smaller change)

- [ ] Write the tests:

```js
expect(contrastRatio("#000000", "#FFFFFF")).toBeCloseTo(21, 2);
expect(contrastRatio("#777777", "#FFFFFF")).toBeCloseTo(4.48, 2);
expect(rgbToHex(hexToRgb("#1F4FBF"))).toBe("#1F4FBF");
expect(oklchToHex(hexToOklch("#F2B705"))).toBe("#F2B705");
expect(isHexColor("red;}")).toBe(false);
expect(rgbToHex({ r: 256, g: 0, b: 0 })).toBeNull();
expect(contrastRatio(nearestPassing("#7B8692", ["#F8F9FA"], 4.5), "#F8F9FA")).toBeGreaterThanOrEqual(4.5);
expect(nearestPassing("#808080", ["#000000", "#FFFFFF"], 7)).toBeNull();
```

- [ ] Run them and see them fail, implement, see them pass, commit.

## Task 2: Document format and merge

**Files:** create `appearance/document.js`, `merge.js` and their tests.

**Produces:**
- `DEFAULT_ID = "fittmm-default"`, `MAX_PALETTES = 20`, `EPOCH = "1970-01-01T00:00:00Z"`
- `emptyDocument(mode = "system") -> doc` (`settingsUpdatedAt: EPOCH`)
- `parseDocument(raw) -> {status: "ok" | "newer" | "invalid", document}`
- `addPalette(doc, {name, light, dark, generated}, now)`, `updatePalette(doc, id, changes, now)`, `duplicatePalette(doc, id, now)`, `deletePalette(doc, id, now)`, `setActive(doc, id, now)`, `setMode(doc, mode, now)`, `restoreDefaults(doc, now)`. All return a new document. `addPalette` and `duplicatePalette` throw at 20.
- `mergeDocuments(local, remote, syncedAt) -> {document, overwritten: string[]}`

Palette shape, mode values and timestamps are as in the design. IDs are UUIDs built from `crypto.getRandomValues`, which also works on a plain `http` LAN address.

**Merge rules:** match by ID, newer `updatedAt` wins, ties go to remote. A tombstone at or after `updatedAt` removes the palette. Keep the newest 100 tombstones. Mode and active ID follow the newer `settingsUpdatedAt`. If the active palette no longer exists, use `DEFAULT_ID`. Drop local entries and settings older than `remote.resetAt`. `overwritten` names palettes changed on both sides since `syncedAt` and different.

- [ ] Write tests named: `rejects bad JSON and non-hex colors`, `leaves a newer version alone`, `refuses a 21st palette and a 41 character name`, `deleting the active palette selects the default`, `duplicate gets a new id and a name within 40 characters`, `merge keeps palettes added on both devices`, `merge lets a later deletion win over an older edit`, `merge reports the palette whose older edit lost`, `merge drops copies older than a data reset`, `an untouched browser never overrides the account's mode`.
- [ ] Run them and see them fail, implement, see them pass, commit.

## Task 3: Palette derivation and contrast checks

**Files:** create `appearance/palette.js`, `contrast.js` and their tests.

**Consumes:** Task 1.

**Produces:**
- `DEFAULT_SETS = {light, dark}` (the six colors in the design example) and `FIXED_TOKENS = {light, dark}` (good, bad, their backgrounds and plate colors, copied from `tokens.css`)
- `generatePalette(seedHex) -> {light, dark}`
- `deriveOtherSet(set, targetMode) -> set`
- `deriveTokens(set, mode) -> {"--concrete": ..., ...}`
- `checkContrast(set, mode) -> [{id, label, ratio, minimum, fix: {key, color} | null, kind: "fail" | "warn"}]`
- `canApply(palette) -> boolean` (text on background at least 3:1 in both sets)

**Token mapping:** background → `--concrete` (and a deeper `--concrete-deep`); surface → `--paper`; text → `--ink`, `--ink-soft`, `--ink-faint` (both at least 4.5:1 on surface and background), `--rule` (decorative) and `--field-rule` (at least 3:1 on surface); primary → `--action`, `--action-hover`, `--action-ink` (black or white, whichever contrasts more), `--focus`; secondary → `--secondary-ink`, `--secondary-rule`; accent → `--accent`.

**Checks:** the list in the design. `fix` changes the user's color, or for a fixed color the background or surface. Line and plate colors only warn, when a custom surface gives them less contrast than the default surface does.

- [ ] Write tests: tokens returned include every name in the mapping; `deriveTokens` output passes the pairs it promises for several sets; `generatePalette` for the seeds `#000000`, `#FFFFFF`, `#F2B705`, `#D7263D`, `#1F4FBF` has no `fail` result in either set; a black-on-black set fails with a fix that then passes; `canApply` is false under 3:1; `FIXED_TOKENS` and `DEFAULT_SETS` equal the values read from `styles/tokens.css`.
- [ ] Run them and see them fail, implement, see them pass, commit.

## Task 4: Theme store and tokens

**Files:** rewrite `src/theme.js`; create `src/theme.test.js`; modify `styles/tokens.css`, `components/BodyCard.css` (goal fill uses `--accent`), `components/MyProgress.js`, `pages/Settings.js`, `pages/Volume.js`, `pages/Stats.js`, `pages/Homepage.js` (re-read colors when `themeKey` changes).

**Consumes:** Tasks 2 and 3.

**Produces:**
- `initTheme()`
- `useTheme() -> {theme, isDark, setTheme, toggle, mode, setMode, document, update(fn), themeKey, saveFailed}`; `theme` is the resolved `"light"` or `"dark"`, so current callers keep working
- `getState()`, `setUser(userId | null)`, `replaceState({document, revision, syncedAt, dirty})`, `subscribe(listener)`

The browser copy is `fittmm_appearance:<userId>` holding `{document, revision, syncedAt, dirty}`. `fittmm_theme` keeps mirroring the mode (removed for System). All components share one store through `useSyncExternalStore`.

In `tokens.css` add `--field-rule: var(--rule)`, `--secondary-ink: var(--ink)`, `--secondary-rule: var(--rule)`, `--accent: var(--action)`. `.f-input` and `.f-select` borders use `--field-rule`; `.f-btn--quiet` uses the two secondary tokens.

- [ ] Write tests: `stored dark stays dark`, `no stored value follows the system and keeps following changes`, `toggle sets an explicit mode`, `default palette sets no inline variables`, `a custom palette sets them and going back removes them all`, `blocked localStorage still applies the theme and reports saveFailed`, `a damaged copy gives the default look`.
- [ ] Run them and see them fail, implement, run the whole web suite, commit.

## Task 5: API

**Files:** create `backend/routers/appearance.py`, `backend/alembic/versions/f2c8d5b0a7e4_user_appearance.py` (revises `e1b7c4a9d6f3`), `backend/tests/test_appearance.py`; modify `core/database.py`, `core/schemas.py`, `main.py`, `routers/auth.py`.

**Produces:**
- Table `user_appearance`: `userid` (primary key, foreign key to `users.id`), `revision` int, `document` JSON, `updated_at`
- `GET /appearance` → `{"revision": 0, "document": null}` or the stored pair
- `PUT /appearance` with `{"baseRevision": int, "document": {...}}` → `{"revision": n, "document": {...}}`; 409 with the same two fields and `detail`; 422 for bad input; 413 over 64 KB

Pydantic models forbid extra fields; `schemaVersion` must be 1; `activePaletteId` is `fittmm-default`, `preset-<lowercase-name>` or a UUID; at most 40 palettes and 100 tombstones. The user always comes from the token, never the request. The save is a single `UPDATE ... WHERE userid AND revision`; no row updated, or a duplicate first insert, is a 409. The server keeps its own `resetAt` whatever the client sends and drops palettes older than it. `DELETE /auth/me/data` stores an empty document with a new `resetAt` and a higher revision. `DELETE /auth/me` removes the row. The migration skips a table that `create_all` already made.

- [ ] Write tests: no token is refused; first save and read back; two users never see each other's document; stale revision gives 409 with the current copy; extra field, bad color, 41 palettes, long name and version 2 give 422; oversize gives 413; data removal resets and an older palette cannot come back; account deletion removes the row; migration upgrade and downgrade on a SQLite database that already has a user.
- [ ] Implement. After the owner's OK, push the branch to the private repository and confirm `tests.yml` passes. Commit.

## Task 6: Sync

**Files:** create `appearance/sync.js`, `sync.test.js`; modify `api/accountApi.js`, `auth/AuthContext.js`, `utils/fittmmStorage.js`.

**Consumes:** Tasks 2, 4 and 5.

**Produces:** `startSync(userId) -> stop()`, `syncNow() -> Promise<{status: "saved" | "offline" | "unavailable" | "readonly", overwritten: string[]}>`; `getAppearance()`, `saveAppearance(baseRevision, document)`; `ApiError` gains `data` with the response body.

Sync runs after sign-in, on `online`, and about a second after a change. On 409 merge and retry, at most three times. 404 means `unavailable`. A newer stored version means `readonly` and nothing is sent. `AuthContext` calls `setUser(me.id)` and `startSync`, and `setUser(null)` on sign-out. On account switch a clean copy of the previous user is removed and an unsent one is kept. Data removal and account deletion clear this browser's copy.

- [ ] Write tests (API mocked at `fetch`): `first sync with no record uploads`, `existing record wins over an untouched browser`, `409 merges and saves both palettes`, `offline keeps the change marked unsent and sends it when back online`, `404 and 500 keep the local copy`, `an edit during a save is sent next`, `a late answer after sign-out is ignored`, `switching accounts keeps unsent palettes and never shows them to the new account`.
- [ ] Run them and see them fail, implement, run the whole web suite, commit.

## Task 7: Appearance page

**Files:** create `pages/Appearance.js`, `Appearance.css`, `Appearance.test.js`, `components/ConfirmDialog.js` (moved out of `Settings.js`, same behavior); modify `App.js` (`/settings/appearance`, signed in), `pages/Settings.js` (add System to the mode buttons and a link to the page).

**Consumes:** Tasks 2 to 4 and 6.

Layout: "Personalization / Appearance" heading, mode radio group, preset cards, saved palettes with Apply, Edit, Duplicate, Rename, Delete, and Restore defaults. Messages for: nothing saved yet, limit reached, offline, not saved on this browser, edit replaced by another device, newer format.

- [ ] Write tests: mode buttons change the page; apply, rename, duplicate, delete; Delete and Restore defaults do nothing on Cancel; Apply is disabled with a reason when `canApply` is false; every control has an accessible name and works from the keyboard.
- [ ] Run them and see them fail, implement, run the whole web suite, commit.

## Task 8: Editor, color picker and preview

**Files:** create `components/ColorPicker.js`, `ColorWheel.js`, `PaletteEditor.js`, `ThemePreview.js`, their CSS and tests.

**Consumes:** Tasks 1 to 3.

**Produces:** `<ColorPicker label value onChange />`, `<PaletteEditor palette onSave onCancel />`, `<ThemePreview set mode />`.

HEX field, three RGB fields, a wheel (hue by angle, saturation by radius) with hue, saturation and lightness sliders, and swatches of the default and plate colors. The editor has Light and Dark tabs, "Generate from one color", a name field and the contrast list with a button for each fix. The preview sets the variables from `deriveTokens` plus `FIXED_TOKENS` on its own container, never on the page.

- [ ] Write tests: HEX and RGB stay in step; `#12` and `300` keep the text and do not call `onChange`; sliders change the color from the keyboard; editing the generated set stops it being overwritten; a fix button clears its warning; preview variables are on the preview only; Cancel changes nothing.
- [ ] Run them and see them fail, implement, run the whole web suite, commit.

## Task 9: Presets, leftover colors and proof

**Files:** create `appearance/presets.js`; modify the CSS files with literal colors where they break a custom palette; modify `e2e/tests/fullstack.spec.js`, `README.md`.

- [ ] Propose preset names and colors with screenshots. Wait for the owner's approval before adding them.
- [ ] Add `PRESETS = [{id: "preset-<name>", name, light, dark}]` with a test that each passes `checkContrast` with no `fail`.
- [ ] Review each literal color outside `tokens.css`. Replace it with a token only where a custom palette breaks it and the default stays the same.
- [ ] Add one end-to-end test: save and apply a palette, then sign in from a fresh browser context and see it.
- [ ] Run the web tests and build; push with the owner's OK and confirm both workflows pass.
- [ ] Check by hand: each page in light and dark with a custom palette, a 375 px wide screen, keyboard only, and the default look against the Task 0 screenshots. State what was not checked (screen reader, Safari, Firefox, if not tried).
- [ ] Document the feature, the `user_appearance` table and its limits in the README. Commit.
