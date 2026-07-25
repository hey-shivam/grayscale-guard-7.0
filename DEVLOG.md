# Grayscale Guard — Development Log

Running record of everything we've tried, what worked, what didn't, and why —
so we don't repeat failed approaches or lose track of open issues.

---

## Core feature approaches

### 1. True system grayscale via WRITE_SECURE_SETTINGS (ADB)
- **What:** Uses Android's built-in accessibility "Daltonizer" feature, set to
  full grayscale (monochromacy) mode — the same one used for color-blindness
  support. This is genuine, pixel-perfect black & white.
- **Requires:** One-time `adb shell pm grant ... WRITE_SECURE_SETTINGS`
  command run from a computer, once per phone.
- **Status:** ✅ Correct approach — this is what gives real black & white
  (not just dimming).
- **Issue hit:** `adb` command not recognized in PowerShell. Root cause:
  platform-tools folder wasn't in the PATH. **Fix:** call `adb.exe` by its
  full path instead of relying on PATH (see README, Step 4).
- **Not yet confirmed working end-to-end** — next real-device test pending.

### 2. Overlay/dimmer (SYSTEM_ALERT_WINDOW permission)
- **What:** Draws a dark, semi-transparent layer over the whole screen.
  No ADB needed at all — fully standalone, one in-app permission tap.
- **Status:** ❌ Rejected by user — only dims/mutes colors, does not produce
  true black & white. Removed from the codebase. Documented here only so we
  don't re-attempt it by mistake.

### 3. Auto-timer using in-app Handler/countdown
- **What:** A simple timer running inside the live app process, counting up
  to X minutes then triggering grayscale.
- **Status:** ❌ Failed in real use — stopped working as soon as the user
  switched to another app. **Root cause:** many phones (especially budget
  Android skins like Infinix/Transsion's XOS) aggressively kill background
  app processes, which kills the in-app countdown along with it.

### 4. Auto-timer using AlarmManager + BroadcastReceiver
- **What:** Schedules a real OS-level alarm (survives the app process being
  killed) that fires a manifest-registered broadcast receiver to trigger
  grayscale directly.
- **Status:** ❌ → ✅ Two real bugs found after device testing, both now fixed:
  1. **Root cause A:** `TimerService` was only ever started right after
     manually turning grayscale ON — never when the app was simply opened in
     normal color. So the "auto-trigger after X minutes" feature was never
     actually watching in the main use case it exists for. **Fix:**
     `MainActivity.onCreate()` now starts `TimerService` unconditionally,
     every time the app opens.
  2. **Root cause B:** the background screen-on/off receiver was registered
     without declaring the "exported" flag Android 13+ requires for
     context-registered receivers. On Android 13+ phones this very likely
     threw an exception during service startup, silently killing the whole
     timer feature before it could ever fire. **Fix:** now passes
     `Context.RECEIVER_NOT_EXPORTED` on API 33+, with a fallback for older
     versions.
- Also added: runtime request for Android 13+'s notification permission
  (`POST_NOTIFICATIONS`) — not the cause of the timer bug, but needed for the
  service's background notification to actually display.
- **Confirmed working (device-tested by user):** grayscale ON/OFF toggle
  itself — true black & white, working correctly. ✅
- **Not yet re-tested:** the two timer fixes above — next test pass needed.

---

## Security bugs found in testing

### PIN bypass via Settings (found by user)
- **Bug:** Settings screen let anyone set a brand-new PIN over an existing
  one without ever entering the current PIN — so turning color back on
  could be unlocked by just walking into Settings and overwriting the PIN,
  defeating the whole point of setting one.
- **Status:** ✅ Fixed in code. Changing or removing an existing PIN now
  requires verification first: either the current PIN, or (new) fingerprint
  / the phone's own lock screen as a "forgot PIN" recovery option — added
  per user request, using Android's BiometricPrompt (never sent anywhere,
  handled entirely on-device by Android itself).
- ⚠️ **Reminder:** confirm this fix is actually in the APK you're testing —
  it requires the updated `SettingsActivity.kt`, `activity_settings.xml`, and
  `build.gradle.kts` (biometric dependency) to be pushed to GitHub and
  rebuilt. If you tested an APK from before this fix was added, you'd still
  see the old bypass behavior even though the code fix exists.



### A. Local Android Studio build
- **Status:** ❌ Blocked. First attempt accidentally ran a blank starter
  project ("My Application") instead of our actual project. User currently
  cannot use Android Studio at all (device/performance constraints).

### B. GitHub Actions cloud build — drag-and-drop upload
- **Status:** ❌ Failed. GitHub showed the generic "Get started with GitHub
  Actions" page, meaning no workflow file was detected.
- **Root cause:** the `.github` folder is hidden by default in most file
  managers (Windows/Mac hide dot-folders), so it silently didn't get
  included when dragging the unzipped folder into GitHub's upload box.

### C. GitHub Actions cloud build — manual workflow file creation
- **Fix applied:** create `.github/workflows/build.yml` directly through
  GitHub's web-based "set up a workflow yourself" editor (typing the full
  path as the filename), instead of uploading it as a dragged file. This
  sidesteps the hidden-folder problem entirely.
- **Status:** 🔄 Retrying now with the corrected, true-grayscale codebase
  (previous attempt was on the older dimmer-based code).

---

## What's unavoidable, regardless of build method
The ADB permission-grant step (Approach 1 above) is a **phone + computer**
requirement — it exists independently of how the APK itself gets compiled
(locally in Android Studio, or in GitHub's cloud). It cannot be skipped for
true black & white; this is an Android security restriction, not a build
limitation. Since Android Studio isn't usable right now, the lightweight
alternative is Google's **"SDK Platform Tools"** — a small ZIP, no
installation required, just unzip and run one command from a plain Command
Prompt or PowerShell window.

---

## Current status (this session)
- [x] True grayscale — **✅ CONFIRMED WORKING** by real-device test.
- [x] Timer bug root-caused to two issues (service never started proactively;
      Android 13+ receiver export crash) — both fixed, not yet re-tested.
- [x] PIN security bypass fixed in code — needs redeploy + retest to confirm.
- [x] Notification permission (Android 13+) added for cleaner background
      service display.
- [ ] End-to-end test on real device after this update — **pending, next
      step**

## Round 3: UI overhaul + timer precision + explicit on/off switch

### Planned changes (logged before starting, per user request)
1. **UI redesign** — modernize both screens (Material Design components,
   status indicator, cleaner layout). Demo mockup to be shown for approval
   before implementation.
2. **Timer bug: "takes extra time to execute"**
   - **Root cause identified:** when you changed the timer duration in
     Settings, the already-running background service kept using the OLD
     duration until the next screen-off/on cycle — it only picked up new
     settings passively via the screen receiver, never immediately. So a
     freshly-set "1 minute" could still be running against a previously
     scheduled longer alarm.
   - **Fix:** `TimerService` will reschedule its alarm immediately every
     time it's told to start/restart (including right after Settings saves
     a change), not just on screen on/off.
3. **"If timer is off it not off, timer not work"**
   - Previously, "disabled" only meant setting minutes to `0` — there was no
     explicit ON/OFF control, which was confusing and easy to get into a bad
     state.
   - **Fix:** adding an explicit **Enable/Disable Auto-Timer switch**,
     separate from the duration value. When OFF, the service actively
     cancels any pending alarm and does not reschedule one, regardless of
     what duration is stored.
4. **Hours / Minutes / Seconds controls** — replacing the single "minutes"
   number field with three separate fields, stored internally as total
   seconds.

### Battery efficiency (user question)
- **Design principle:** no polling/loop anywhere in this app. Every trigger
  is event-driven: the screen on/off broadcast (fired by Android itself,
  free to listen for) and `AlarmManager` one-shot alarms (Android wakes the
  receiver at the exact time, then goes back to sleep — no background CPU
  usage in between).
- The "ignore battery optimizations" permission requested earlier exists
  only so Android doesn't kill this lightweight listener — it is not a sign
  the app itself uses significant battery. Confirmed no wake locks are held
  anywhere in the code.

### New feature: Session Length (auto turn OFF after running X time)
- **What:** separate from "Auto-start" (turns grayscale ON after being idle
  in color for X time), this turns grayscale back OFF automatically after
  it's been running for X time — e.g. "only stay in grayscale for 20
  minutes, then return to color on its own."
- **Design:** implemented the same lightweight way — a single `AlarmManager`
  alarm scheduled the moment grayscale turns on (manually or automatically),
  cancelled if color is restored early. No PIN needed for this automatic
  transition (only manual restores require the PIN).
- Renamed `PinManager` → `SettingsManager` to reflect it now stores PIN +
  both timer configs. Added a dedicated `AlarmScheduler` to keep the
  auto-start and session-end alarm logic in one symmetric place.
### Status: ✅ Implemented — renamed to SettingsManager, added AlarmScheduler,
new SessionEndReceiver, tabbed Settings UI (Timer / Security), hr/min/sec
fields for both timers, explicit on/off switches for both. Not yet
device-tested.

- [ ] GitHub Actions build succeeds (green checkmark) — Pass / Fail: ____
- [ ] APK installs on phone without error — Pass / Fail: ____
- [ ] Grayscale ON/OFF toggle — **already confirmed ✅ working**
- [ ] Setting a 1-minute timer, then switching to another app WITHOUT
      manually turning grayscale on first, triggers grayscale automatically
      after 1 minute — Pass / Fail: ____ (this is the specific case that was
      broken before)
- [ ] PIN correctly blocks turning color back on when set — Pass / Fail: ____
- [ ] Settings screen blocks changing/removing PIN without current PIN or
      biometric/device-lock verification — Pass / Fail: ____
- [ ] Fingerprint / phone-lock recovery successfully unlocks PIN section
      when "Forgot PIN" is chosen — Pass / Fail: ____
- [ ] Auto-start: saving a new duration takes effect immediately (no more
      "extra time" delay) — Pass / Fail: ____
- [ ] Auto-start OFF switch actually stops it from triggering — Pass / Fail: ____
- [ ] Session length: turning grayscale on manually auto-restores color
      after the set duration — Pass / Fail: ____
- [ ] Session length OFF switch means grayscale stays on indefinitely until
      manually turned off — Pass / Fail: ____
- [ ] Battery usage looks reasonable in phone's battery stats after a day
      of normal use — Pass / Fail: ____

## Round 4: default states, number-field UX, sequencing confirmation

### Bug: Auto-start defaulted to ON for new installs
- **Found by user:** opening the app for the first time showed Auto-start
  already switched on (15 min default), when both timers should start OFF
  until the user deliberately turns them on.
- **Fix:** changed the default from `true` to `false` — both Auto-start and
  Session length now default to OFF, matching each other.

### Bug: typing a number replaced only part of the field
- **Found by user:** tapping a pre-filled field (e.g. showing "15") and
  typing "1" then "0" produced garbled results like "010" instead of
  cleanly replacing it with "10".
- **Root cause:** the field kept its old text selected/positioned in a way
  that let new keystrokes insert rather than replace.
- **Fix:** all six hour/minute/second fields now select their entire
  existing value the instant you tap into them, so the first key you type
  replaces it cleanly — standard number-field behavior.

### Confirmed: Auto-start → Session-length sequencing works as intended
User asked to double check: "Auto-start = 10 min, Session length = 20 min
→ grayscale should start after 10 min of color, and the 20-minute session
clock should only start counting from the moment the screen actually turns
grey — not from when the app was opened."
- **Traced through the code — this is exactly what happens:**
  1. `AlarmScheduler.scheduleAutoStart()` sets a 10-minute alarm the moment
     color starts (screen on / app open).
  2. When that alarm fires, `GrayscaleTriggerReceiver` turns grayscale ON,
     then immediately calls `AlarmScheduler.onGrayscaleTurnedOn()`.
  3. That function is what starts the 20-minute session-length alarm — so
     the session clock only ever starts at the exact moment grayscale
     actually turns on, never before.
- Status: ✅ logic confirmed correct by code trace, not yet device-tested
  end-to-end for this specific 10-then-20 scenario.

## Round 5 (SUPERSEDED — see the Round 5 entry below for what actually happened)
> Note added later: this entry was an interrupted planning pass that got
> partially written before the user's "stop adding features" message came
> through. Some of what's listed below (bedtime, tile, widget, activity log,
> onboarding) was paused in Round 6 and never fully completed. Kept here
> only for historical accuracy — see PROJECT_STATUS.md for the actual
> current feature list.

## Round 5: Full feature expansion (UI polish + Bedtime + Tile + Widget + History + Onboarding)

### Planned, logged before starting per user request — "add all option you discuss"
1. **Visual polish**: gradient button, glowing status circle, light + dark
   theme (follows system automatically via `values-night`).
2. **Timer field steppers**: a shared +/- adjuster for whichever hr/min/sec
   field is currently focused, plus quick preset chips (15m/30m/1h etc.) —
   simplified from "a +/- pair on every single field" to keep the UI from
   getting cluttered on a narrow phone screen. Documenting this simplification
   explicitly so it's a known, deliberate choice, not a missed requirement.
3. **Bedtime schedule** (new): grayscale turns on/off at fixed clock times
   daily (e.g. 8 PM–7 AM), independent of the duration-based timers.
4. **Quick Settings tile**: toggle from the notification shade.
5. **Home screen widget**: toggle from the home screen.
6. **Activity log**: on-device only, last 50 events, viewable in-app.
7. **Onboarding screen**: shown once on first open.

### Security note carried into Tile/Widget design
Both the Quick Settings tile and the home screen widget can turn grayscale
ON freely (matches existing rule: turning on never needs a PIN). If a PIN is
set and someone tries to turn it OFF from the tile/widget, it opens the app
to go through the normal PIN flow instead of bypassing it — keeping the
security model consistent everywhere grayscale can be toggled from.

### Status: 🔄 Implementing now, not yet device-tested.

## Round 5: Full feature batch (bedtime schedule, QS tile, widget, activity log, onboarding, polished UI)

### Planned (all items from the brainstorm, per "add all option" request)
1. Bedtime schedule — clock-time-based grayscale window (e.g. 8 PM–7 AM),
   independent of the duration-based Auto-start/Session timers.
2. Quick Settings tile — toggle from the notification shade.
3. Home screen widget — 1-tap toggle button on the home screen.
4. Activity log — running history of every on/off event and what caused it.
5. Onboarding screen — one-time explainer shown on first open only.
6. Polished UI — gradient glow status icon, gradient button, automatic
   light/dark theme (follows phone's system setting, no extra toggle needed).

### Known limitations going in (documented up front, not bugs — inherent
trade-offs of these specific features)
- **Bedtime schedule** uses `AlarmManager.setRepeating`, which Android
  deliberately makes inexact for battery reasons — expect drift of a few
  minutes on the exact trigger time, which is fine for a daily bedtime
  window but wouldn't be for split-second timing.
- **Quick Settings tile / home screen widget and the PIN:** neither can pop
  up a text-entry PIN dialog the way the app can. If a PIN is set, tapping
  the tile/widget to turn color back ON will instead just open the app to
  the PIN prompt, rather than silently bypassing it — turning grayscale ON
  from either still works with one tap, no PIN needed (as before).
- Eye icon doesn't yet visually swap to a "grayscale/off" variant when
  active — same icon, different background glow color for now.


- [ ] Fresh app open shows BOTH Auto-start and Session length OFF by default
      — Pass / Fail: ____
- [ ] Typing a number into any hr/min/sec field cleanly replaces the old
      value (no more "010"-style garbling) — Pass / Fail: ____
- [ ] Auto-start = 10 min, Session length = 20 min: grayscale turns on at
      ~10 min, then color returns at ~20 min AFTER that (not 20 min from
      app open) — Pass / Fail: ____

## Round 6: STOP — user requested pausing new features to stabilize existing bugs first

Per explicit user request: **no new features until Timer/Session length are
solid.** Round 5's feature batch (bedtime, QS tile, widget, activity log,
onboarding, polished UI) is paused, not abandoned — will resume once the
core timer functionality is confirmed stable.

### Root cause found: switch-off silently failing to save
- **User-reported symptom:** "when I enable auto-start and save, then later
  turn it off and save, I sometimes have to save again for it to actually
  turn off."
- **Root cause:** the Save button's logic required the number fields (hours/
  minutes/seconds) to contain valid numbers before it would save ANYTHING —
  including just the switch's on/off state. If the number fields were left
  in a bad state (e.g. from the typing bug below), turning the switch off
  and hitting Save would silently do nothing at all, because the whole save
  was blocked by the invalid numbers, even though the numbers are irrelevant
  when the switch is being turned off.
- **Fix:** the switch's on/off state now always saves, regardless of what's
  in the number fields. The duration fields are only validated/required
  when the switch is actually being turned ON.
- This likely also explains **"sometimes automatically grayscale works"** —
  a switch that failed to persist as OFF would still be "on" from the
  service's perspective, causing it to trigger unexpectedly. Should be
  resolved by the above fix — needs confirmation.

### Bug: number field typing issue was NOT actually fixed last round
- **User-reported symptom:** field pre-filled with e.g. "0", typing "10"
  still produces "010" — same bug as before, the earlier fix didn't hold.
- **Root cause (more precise this time):** the previous fix called
  `selectAll()` immediately when the field gained focus. But Android's
  numeric soft keyboard resets the text cursor/selection right after it
  finishes appearing — which happens AFTER the focus event, undoing the
  selectAll() a moment later.
- **Fix:** the selectAll() call is now deferred one frame (via `view.post{}`)
  so it runs after the keyboard has settled, instead of racing against it.
- Status: 🔄 not yet device-tested — this is the second attempt at this
  specific bug, please test carefully and report exact behavior if it's
  still wrong (which field, what you typed, what appeared).

## Next test checklist — Round 6
- [ ] Type "10" into a pre-filled field (e.g. showing "15") — should show
      clean "10", not "010" or similar — Pass / Fail: ____
- [ ] Turn Auto-start switch OFF, tap "Save Auto-start" ONCE — should take
      effect immediately, no need to save twice — Pass / Fail: ____
- [ ] Same test for Session length switch — Pass / Fail: ____
- [ ] No more unexpected/unintended automatic grayscale triggers after the
      above fixes — Pass / Fail: ____

### Cleanup: removed half-finished feature files that would have broken the build
Found `ActivityLog.kt` and `BedtimeScheduler.kt` already present from before
this pause request — leftover from Round 5 being started. `BedtimeScheduler.kt`
referenced `SettingsManager` methods and receiver classes that don't exist
anywhere else in the project, which would have caused a compile failure on
the next build. Removed both since nothing else in the app referenced them.
Project is back to a clean, compilable state — just the core app plus the
Round 6 bug fixes below. The bedtime/activity-log/etc. feature batch remains
paused, to be properly (re)implemented later once core timer behavior is
confirmed stable.

## Round 7: Full self-audit + polished UI implementation

Per user request: reviewed every file in the project myself, fixed what I
found, then implemented the gradient/glow UI design we'd discussed earlier.

### Bugs found and fixed during self-audit
1. **Reopening the app silently reset an in-progress Auto-start countdown.**
   Every app open called a function that always rescheduled the alarm from
   scratch — so setting Auto-start to 10 minutes, then reopening the app at
   minute 8 just to check on it, would silently push the trigger back to a
   fresh 10 minutes. Fixed by splitting this into two functions: one that
   always resets (used when the screen genuinely turns on, or when you
   deliberately change the duration in Settings) and one that only ensures
   an alarm exists without resetting it (used for routine app-opens).
2. **Exact-alarm permission was silently redirecting to system settings on
   every single app open**, with no confirmation — jarring UX. Now asks
   first via a dialog, same pattern already used for the battery-optimization
   permission.
3. **Session length duration changes didn't apply immediately** if a session
   was already actively running — now they do, via the same
   "force reschedule now" pattern used for Auto-start.
4. **More leftover dead code found:** `SettingsManager.kt` had unused
   bedtime-schedule and onboarding methods left over from the paused Round 5
   batch. Harmless (nothing referenced them, so they didn't break the
   build), but removed for a clean, unambiguous codebase.

### UI polish implemented (as discussed/previewed earlier)
- Automatic light/dark theme — no extra toggle needed, uses Android's
  existing `DayNight` theme support plus a `values-night/colors.xml`
  override, so it follows the phone's system setting automatically.
- Main screen: gradient-glow circular status icon (eye), gradient toggle
  button with elevation/shadow, color-coded status chips for both timers
  that now dynamically switch color/background based on actual on/off state
  (previously static regardless of state).
- Settings screen: matching background color for visual consistency with
  the main screen.
- Known limitation, unchanged from earlier: the eye icon doesn't yet swap
  to a distinct "off" variant when grayscale is active — same icon, the
  glow color/background is what changes for now.

### Status: ✅ implemented, not yet device-tested.

## Round 8: Fixed broken XML from Round 7's edit

### Build failure: malformed ic_eye.xml
- **Symptom:** GitHub Actions build failed at `parseDebugLocalResources`
  with `The markup in the document following the root element must be
  well-formed` at `ic_eye.xml:11:3`.
- **Root cause:** my own editing tool left a duplicate `</vector>` closing
  tag at the end of the file during the Round 7 UI polish pass — a mistake
  on my end, not something you did.
- **Fix:** removed the duplicate tag. Then validated **every** XML file in
  the project (including AndroidManifest.xml) with `xmllint` to catch any
  other similar issues before you rebuild again — all clean.
- Also noted for future rounds: run this XML validation pass as a standard
  last step before re-zipping, to catch this class of mistake before it
  reaches a build.

## Round 9: Background blobs + font size bump (user chose Option 1 design)

- Confirmed via user's own device screenshot: build succeeded, gradient
  icon/button/theme rendering correctly on real hardware. ✅
- Added two soft, translucent decorative "blob" shapes behind the main
  screen content (green + purple radial gradients), matching the chosen
  preview design. Colors have separate light/dark values so they still look
  good in dark mode.
- Bumped font sizes slightly across the main screen per user feedback
  ("little medium, not too much"): title 16→18sp, status 13→14sp, button
  16→17sp, chips 12→13sp, Settings link 14sp (was unset/default).
- Validated all XML files with `xmllint` before packaging this time, to
  catch any malformed-XML mistakes before they reach a build (lesson from
  Round 8's ic_eye.xml bug).

## Round 10: Fixed status bar color mismatch

- **User feedback:** actual phone screenshot looked different from the
  preview — most visibly, a solid purple status bar clashing with the cream
  background below it, unlike the seamless look in the mockup.
- **Root cause:** the app's theme had zero color customization, so Android
  fell back to Material Components' library default purple for the status
  bar, which never matched our actual cream/dark surface colors.
- **Fix:** status bar now explicitly matches the app's own background color
  (`surface_bg`) exactly, with correct light/dark status bar icon color for
  each theme mode (dark icons on the light cream background, light icons on
  the dark background) so it reads correctly in both.
- Also noted: the screenshot shared was from before the Round 9
  blob-background update — once rebuilt with the latest zip, those should
  now appear too.

## Round 11: Blob visibility and button gradient fix

- **User's real device screenshot confirmed:** status bar fix from Round 10
  worked (seamless now). Blobs ARE rendering, just too faint/cut-off to
  really notice. Button showed as flat solid navy with no visible gradient.
- **Blob fix:** increased opacity significantly (light mode: ~87% at center,
  dark mode: ~40%), doubled the blob sizes (140→220dp, 110→180dp), increased
  the gradient radius to match, and pulled them further onto the visible
  screen (less negative margin cutting them off at the edges).
- **Button gradient fix:** the two gradient colors (`button_start`/
  `button_end`) were too close in value to read as a visible gradient —
  changed the light-theme start color to a more vivid indigo/violet for
  real visible contrast against the dark end color.
- Status: 🔄 pushed, not yet re-confirmed on device.

## Round 12: Full gradient theme, hr/min/sec clarity, blank-field fix, re-check

### Bug fixed: blank hr/min/sec fields forced manual "0" entry
- **User-reported:** entering only "10" in Minutes and leaving Hours/Seconds
  blank blocked the whole save, forcing you to manually type "0" into the
  other two fields.
- **Fix:** blank or unparseable fields now simply count as 0 automatically,
  same as if you'd typed it — `readHms()` no longer returns null/blocks the
  save for this reason. Only a genuinely zero total duration (all three
  effectively 0) while the switch is ON still shows a warning.

### UX fixed: couldn't tell which field was hours/minutes/seconds
- **User-reported:** once you type a number into a field, its placeholder
  hint ("hr"/"min"/"sec") disappears, so there's no way to tell which is
  which anymore.
- **Fix:** added a small permanent label ("Hours"/"Minutes"/"Seconds") under
  each field that never disappears, regardless of what's typed.

### UI: gradient extended across the whole app, richer color
- Added a proper top-to-bottom gradient background (replacing the flat
  single color) used on BOTH the main screen and Settings screen, with
  matching light/dark variants.
- All Settings buttons (Save Auto-start, Save Session Length, Set PIN,
  Unlock-to-change-PIN) now use the same rich gradient style as the main
  toggle button, for visual consistency throughout instead of just one
  screen.
- The active Timer/Security tab now visually highlights with the gradient;
  the inactive tab uses the muted chip style.

### Full code re-check performed
Verified `readHms()`'s signature change didn't leave any stale nullable
references anywhere else in the codebase, and re-validated every XML file
with `xmllint` before packaging (now a standard last step every round).

### Status: 🔄 implemented, not yet device-tested.
