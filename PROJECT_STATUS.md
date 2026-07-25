# Grayscale Guard — Project Status

**This file is self-contained.** If this chat is ever lost, read this one
file (and `DEVLOG.md` for full blow-by-blow detail) to fully understand
what this app is, what it currently does, and everything that's been tried.

---

## What this app is
An Android app built for a parent to discourage their 2.8-year-old daughter
from over-using a phone: it turns the entire screen true black-and-white on
demand, or automatically, making the phone visually boring. Runs entirely
offline, no accounts, no internet connection used anywhere.

## Current version: v1.2
(Versioning added retroactively — see changelog below for what each version
added. "Round" numbers referenced here match section headers in `DEVLOG.md`
if you want the full detailed history of a specific change.)

---

## Current feature set (as of v1.0)

### Core toggle
- One button, true system-level black & white (not a dimmed approximation)
  — uses Android's built-in accessibility grayscale (Daltonizer) feature.
- Requires a **one-time** `adb` permission grant per phone (see README.md)
  — this is an unavoidable Android security restriction, not a limitation
  of the app itself.

### Two independent timers (Settings → Timer tab)
- **Auto-start**: turns grayscale ON automatically after the screen has
  been in normal color for a set duration (hours/minutes/seconds). Has its
  own ON/OFF switch, defaults to OFF.
- **Session length**: turns color back ON automatically after grayscale has
  been running for a set duration — e.g. "only 20 minutes at a time." Own
  ON/OFF switch, defaults to OFF. No PIN needed for this automatic
  transition.
- Both use lightweight one-shot `AlarmManager` alarms — no polling loop,
  minimal battery impact by design.
- Reopening the app does NOT reset an in-progress countdown (fixed in
  Round 7) — only a genuine new screen-on, or a deliberate settings change,
  resets the timer.

### Security (Settings → Security tab)
- Optional parent PIN, required only to turn color back ON manually.
- Changing/removing an existing PIN requires proving identity first: either
  the current PIN, or (if forgotten) fingerprint / the phone's own lock
  screen, via Android's BiometricPrompt.

### UI
- Gradient glow status icon, gradient primary button, soft decorative
  background blobs.
- Automatic light/dark theme — follows the phone's system setting via
  Android's built-in `DayNight` theme + `values-night` resource overrides.
- Status bar color matches the app background (fixed in Round 10 — was
  previously showing a clashing default purple).

### Reliability
- Battery-optimization exemption and exact-alarm permission requested from
  the user (with explanation dialogs, not silent redirects) so the
  background timers keep working on aggressive Android skins (this app was
  specifically tested against Infinix/Transsion's XOS, known for killing
  background apps more aggressively than stock Android).

## NOT currently implemented (paused, not abandoned)
Per explicit user request ("don't add features, fix bugs first"), these
were designed/discussed but are **not** in the current build:
- Bedtime schedule (fixed clock-time window, e.g. 8 PM–7 AM daily)
- Quick Settings tile (toggle from notification shade)
- Home screen widget
- Activity log / history screen
- Onboarding screen for first-time users

If resumed later, note: some early scaffolding for these was written and
then deliberately deleted (Round 6 and Round 7) because it was left in a
broken, uncompilable state — don't be surprised if traces of the design
discussion exist in `DEVLOG.md` without matching code.

---

## Full version changelog

| Version | What changed |
|---|---|
| v0.1 | Initial concept: dimmer/overlay approach (no ADB needed). **Rejected** by user — only dimmed color, not true black & white. |
| v0.2 | Switched to true system grayscale via `WRITE_SECURE_SETTINGS` + one-time `adb` command. Core approach ever since. |
| v0.3 | Fixed background timer reliability: replaced in-app countdown with `AlarmManager` + `BroadcastReceiver` (survives app being killed). Fixed Android 13+ receiver crash (missing exported flag). |
| v0.4 | Fixed PIN security bypass (could overwrite PIN without knowing the old one). Added fingerprint/device-lock recovery via BiometricPrompt. |
| v0.5 | Added second independent timer ("Session length" — auto turn OFF). Split Settings into Timer/Security tabs. Added hour/min/sec fields with ON/OFF switches for both timers. |
| v0.6 | Fixed: switch-off state failing to save when duration fields were invalid. Fixed (2nd attempt): number field typing bug via deferred `selectAll()`. Removed broken leftover files from a paused feature batch. |
| v0.7 | Full self-audit: fixed silent countdown-reset-on-app-open bug, fixed exact-alarm permission silently redirecting every app open, fixed session-length not applying immediately if already active. Implemented polished gradient/glow UI with automatic light/dark theme. |
| v0.8 | Fixed a malformed XML file (duplicate closing tag) that broke the GitHub Actions build. |
| v0.9 | Added decorative background blobs, increased font sizes slightly, per user's chosen mockup direction. |
| v1.0 | Fixed status bar color clashing with app background (was using an unstyled Material Components default purple). |
| v1.1 | Fixed blob visibility (too faint/cut off) and button gradient (colors too close to read as a gradient) based on real device screenshot feedback. |
| v1.2 | Fixed blank hr/min/sec fields forcing manual "0" entry. Added persistent Hours/Minutes/Seconds labels that don't disappear when typing. Extended the gradient theme across the whole app (both screens, all buttons, active tab highlight), not just the main screen. |

---

## Build & deploy quick reference
- **No Android Studio used** — built via GitHub Actions (cloud build),
  triggered by pushing to the repo. Workflow file: `.github/workflows/build.yml`.
- Output: a debug APK, downloaded from the Actions run's Artifacts section,
  sideloaded onto the phone directly (not published to Play Store).
- The one manual step outside GitHub: granting `WRITE_SECURE_SETTINGS` via
  `adb` from a computer, once per phone — see `README.md` Step 6 for the
  exact command and a lightweight (no Android Studio) way to do it.
- **Always validate XML before packaging** (`xmllint --noout` on every
  `.xml` file) — Round 8 shipped a broken build from an XML typo that this
  would have caught.

## Known untested items (as of v1.0)
- End-to-end device test of the Round 7–10 changes together (countdown
  reset fix, status bar fix, blobs, font sizes) — each was fixed based on
  code review or partial feedback, not yet all confirmed together on-device.
- The full checklist in `DEVLOG.md` has per-round pass/fail checkboxes; most
  are still unchecked pending user testing.

## File guide (for whoever reads this next)
- **`PROJECT_STATUS.md`** (this file) — read first. High-level, current,
  self-contained.
- **`DEVLOG.md`** — the detailed round-by-round log this file summarizes.
  Read it for the full reasoning/root-cause behind any specific fix.
- **`README.md`** — end-user setup instructions (GitHub Actions build steps,
  the one-time `adb` command, phone-specific battery settings).
