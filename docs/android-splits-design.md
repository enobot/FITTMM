# Workout splits on Android

## What and why

The website lets me start a plan from a split and change what it suggests. The Android
app should offer the same thing, still entirely on the phone.

## How it works for the user

On "Create a plan", under the day checkboxes:

- **Split (optional)**: Build it myself (default), Full body, Upper / Lower,
  Push / Pull / Legs, Body part, Custom (up to 7 named days, each with muscle checkboxes).
- **Equipment**: full gym, dumbbells and a bench, or bodyweight and a pull-up bar.
- One card per ticked weekday with its split day (changeable), the exercises and 3 × 8–12.
- Weekly sets for each muscle: 1 for the main muscle, 0.5 for a helper.

The existing plan name field is used; when it's blank the split's name is. Continue opens
the exercise screen with the picks selected, and that screen lists the day's picks with
Remove. Going back keeps the days and split. As on the website, continuing again rebuilds
the picks. Sets and reps are shown only and aren't saved. "Build it myself" is unchanged.

## Ways I considered

- **Port the rules to Java and extend Create a plan (chosen):** same behaviour as the web,
  but the rules live in two places. A test built from the web's output catches drift.
- A separate "Start from a split" screen: leaves Create a plan alone, works differently.
- One data file shared with the web: one copy of the lists, but changes the web code too.

## Plan

1. `logic/SplitPlans.java`: the rules and lists from `frontend/src/utils/splitPlans.js`.
2. `logic/SplitSetup.java`: the picker's choices and preview, with no Android classes.
3. Create a plan screen: the picker and preview (`SplitSection.kt`).
4. Exercises screen: "Selected for <day>" with Remove.

Tests: `SplitPlansTest` (rules, library names, and `website_split_plans.txt`, written by
running the web's rules) and `SplitSetupTest`.
