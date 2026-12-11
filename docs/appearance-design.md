# Appearance and color palettes: design (phase 1, website)

Status: draft, waiting for approval. Dated 2026-12-10. Base: FITMM `main` (`5a7027b`).

## Intent

Let people make FITTMM look the way they like, and keep that look on every browser where they sign in, without making the app harder to read.

## Phases

1. **Shared theme format and website** (this document).
2. Themes from a photo, and JSON export and import, on the website.
3. Android, saved on the phone. Themes move between devices by export and import.
4. iOS, after the iPhone app exists.

## Goals

- Settings, Personalization, Appearance: Light, Dark and System modes.
- Preset palettes and custom palettes (primary, secondary, accent, background, surface, text).
- Color picking by HEX, RGB, color wheel and swatches.
- A full palette generated from one chosen color.
- Live preview before applying.
- Save, name, edit, duplicate and delete palettes. Restore FITTMM defaults.
- Offline use, and sync through the account.
- WCAG 2.2 AA contrast checks with suggested fixes.

## Non-goals

Photo themes, export and import, Android, iOS, new fonts or layouts, and any change to what the app does besides appearance.

## Anti-goals

- The default FITTMM look changing for someone who never opens Appearance.
- A palette that leaves someone unable to read the screen and find their way back.
- Losing a saved palette without being told.

## Approaches considered

| Approach | Gain | Cost |
|---|---|---|
| **One versioned JSON record per account (chosen)** | Least code. Storage, sync and later export share one format | Merging two devices' changes needs careful tests |
| One database row per palette | Devices editing different palettes don't collide | More endpoints and tests, an offline queue, and a second format for export |
| Firebase Firestore | Offline sync built in | Second database, new security rules, larger download |

## Theme format (version 1)

```json
{
  "schemaVersion": 1,
  "mode": "system",
  "activePaletteId": "fittmm-default",
  "settingsUpdatedAt": "2026-12-10T18:00:00Z",
  "palettes": [
    {
      "id": "random UUID",
      "name": "Morning run",
      "light": { "primary": "#1F4FBF", "secondary": "#18212B", "accent": "#1F4FBF",
                 "background": "#E8EBED", "surface": "#F8F9FA", "text": "#18212B" },
      "dark":  { "primary": "#6F95FF", "secondary": "#E9EDF1", "accent": "#6F95FF",
                 "background": "#161C22", "surface": "#212A33", "text": "#E9EDF1" },
      "generated": "dark",
      "updatedAt": "2026-12-10T18:00:00Z"
    }
  ],
  "deletedPalettes": [ { "id": "random UUID", "deletedAt": "2026-12-10T18:00:00Z" } ]
}
```

- Limits: 20 saved palettes, names of 1 to 40 characters, colors as `#RRGGBB` only, 64 KB in total.
- Every palette has a light and a dark set. `generated` names the set that was worked out automatically (`light`, `dark` or `null`). That set follows the other one until the user edits it, which sets `generated` to `null`.
- A document with a newer `schemaVersion` than the website knows is left untouched and the default look is shown.

## How colors reach the screen

- `styles/tokens.css` stays the definition of the default look. With `fittmm-default` active, nothing is overridden.
- For any other palette, one module works out every existing token from the six colors (for example `--paper` from surface, `--ink-soft` from text, `--action-hover` from primary) and sets them as CSS variables on the page root.
- The color math (conversion, harmony, contrast) is our own code, with no new libraries.
- **Primary:** main buttons, links, selected controls. **Secondary:** the text and border of secondary buttons. **Accent:** progress and goal fills. The default look keeps today's colors in all these places.
- **Fixed in every palette:** success, warning and error colors, plate colors and the progress chart's line colors. Volume and visitor bars and the body weight line follow primary.
- Hardcoded colors are replaced with tokens only where they would break a custom palette. The default look must not change.

## Appearance page

- Its own page at `/settings/appearance`. The Appearance section in Settings links to it.
- Mode choice, preset cards, saved palettes (apply, edit, duplicate, rename, delete) and an editor.
- The editor previews on a sample card (heading, text, buttons, input, status messages, a small chart). The rest of the page changes only on Apply.
- The color wheel also works from the keyboard, through hue, saturation and lightness sliders.
- Delete and Restore defaults ask first. Restore defaults sets System mode and the FITTMM palette, and keeps saved palettes.
- Preset colors are **not chosen yet**. They will be shown for approval before they are added.

## Contrast checks

- 4.5:1 for text: text on background and surface, text on buttons, links, and the fixed success and error colors on background and surface.
- 3:1 for input and secondary button borders, focus rings and fills. Secondary button text needs 4.5:1.
- A warning appears if a custom surface makes a chart line or plate color harder to see than in the default look.
- The default FITTMM palette is not checked or changed (see known issues).
- Each failure names the two colors and offers the nearest passing color. For a fixed color, the fix adjusts the background or surface.
- A palette with warnings can be saved and applied. Applying is blocked only when body text is under 3:1.
- Presets and generated palettes must pass the 4.5:1 and 3:1 checks.

## Saving and sync

- Existing choices carry over: a stored Light or Dark stays, and no stored choice becomes System. If the account already has a saved record, the record wins over the browser's old choice. System follows the device while the page is open. The top bar toggle still works and sets Light or Dark.
- A copy is kept in the browser per account and applied before the page draws. Signing out shows the default palette.
- New table `user_appearance` (user ID, revision, document, updated time), added by an Alembic migration that changes no existing table.
- `GET /appearance` returns the revision and document. `PUT /appearance` sends the document with the revision it was based on. If that revision is old, the server answers 409 with the current copy.
- On 409 the website merges and saves again: palettes are matched by ID and the newer `updatedAt` wins, a deletion wins over an older edit, and mode and active palette come from the newer `settingsUpdatedAt`. A merge may go over 20 palettes; the server accepts up to 40 and the page asks the user to delete some before adding more. If the same palette was edited on two devices, the older edit is lost and the page says so.
- Changes made without a connection stay in the browser and are sent when it returns or on the next visit. Unsent changes are kept when another account signs in on the same browser, and are never shown to that account.
- The site does not open without a network today, and this work does not change that. If the API does not have the endpoint yet, the website works locally.
- The server accepts only this format, only for the signed-in user. Account deletion removes the record. "Remove my data" resets it to the defaults and records the time as `resetAt`, and every browser discards copies and unsent changes older than that.

## Testing

Tests are written first.

- Color math against published WCAG ratios, generation, merging, format checks, and carrying over the old setting.
- Components: editor, preview, confirmations, keyboard use.
- API: sign-in required, one user cannot read or change another's, 409, bad input, size limits, data removal.
- Migration applied to a database with existing users.
- End to end: save a palette, then see it in a second browser.
- By hand: every page in light and dark with a custom palette, narrow screens, and the default look compared before and after.

The web tests passed on the older local checkout (27 of 27). A new baseline is taken on `main` before any change. Backend and end-to-end tests have not been run yet.

## Release

Work happens on a new branch from FITMM `main`. Merging into `main` redeploys the website and the API and runs the migration, so it waits for approval.

## Known issues in the current look (not changed here)

Faint text is 3.09 to 3.52:1 and the success color on the page background is 4.46:1, where 4.5:1 is needed. Input and secondary button borders are 1.3 to 1.6:1, where 3:1 is needed. Fixing them changes the default look, so it needs its own approval.

## Left to the builder

File and component names, the exact formulas for derived colors, and the page layout within the above.
