# Grayscale Guard — Setup Guide (GitHub Cloud Build, No Android Studio)

This builds the actual installable APK for free, in the cloud, using GitHub.
You only need a web browser to build it. Installing it on your phone is just
like installing any normal app. There is one small, unavoidable step for the
*true black & white* feature specifically — explained in Step 5 below — but
it does NOT require Android Studio, just a tiny free tool.

## 1. Create a free GitHub account (if you don't have one)
https://github.com/signup — just an email + password, like any website.

## 2. Create a new repository
- Click **"+"** (top right) → **New repository**.
- Name it anything, e.g. `grayscale-guard`. Click **Create repository**.

## 3. Upload the project files
- Unzip `GrayscaleGuard.zip` on your computer (double-click it, no software
  needed).
- On your new repo's page, click **"uploading an existing file"**.
- Drag in the **contents** of the unzipped `GrayscaleGuard` folder (not the
  folder itself) — everything EXCEPT the `.github` folder, since hidden
  folders often don't survive drag-and-drop (this bit us last time).
- Click **Commit changes**.

## 4. Add the build workflow manually (this is the fix for last time)
- Go to the **Actions** tab → click **"set up a workflow yourself"**.
- At the top, clear the filename box and type exactly:
  ```
  .github/workflows/build.yml
  ```
- Paste this into the editor body:

```yaml
name: Build APK

on:
  push:
    branches: [ main ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout code
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

      - name: Set up Android SDK
        uses: android-actions/setup-android@v3

      - name: Generate Gradle wrapper
        run: gradle wrapper --gradle-version 8.7

      - name: Build debug APK
        run: ./gradlew assembleDebug --stacktrace

      - name: Upload APK
        uses: actions/upload-artifact@v4
        with:
          name: GrayscaleGuard-apk
          path: app/build/outputs/apk/debug/app-debug.apk
```

- Scroll down, click green **"Commit changes..."**, confirm.
- Go to **Actions** tab — "Build APK" should now be running (green dot →
  green check ✅ after 3–5 minutes).

## 5. Download and install the APK
- Click the finished (✅) workflow run → scroll to **Artifacts** → download
  **GrayscaleGuard-apk** (a zip) → unzip it to get `app-debug.apk`.
- Transfer it to your phone (email to yourself, Google Drive, USB, etc.) and
  tap it to install. Android will warn about "unknown sources" the first
  time — this is normal for any app outside the Play Store; tap through it.

## 6. The one unavoidable step: grant the grayscale permission
True black-and-white (not a dimmed approximation) requires one Android
permission that can only be granted from a computer, once. This is an
Android security rule — no app, from anywhere, can skip it.

- **You do NOT need Android Studio for this** — just Google's small
  "Platform Tools" download:
  1. Go to https://developer.android.com/tools/releases/platform-tools
  2. Download the version for your computer's OS (Windows/Mac/Linux) — it's
     a small ZIP, a few MB.
  3. Unzip it anywhere (e.g. your Desktop). No installation, no setup.
- Connect your phone via USB with **USB debugging** turned on:
  - **Settings → About phone → tap "Build number" 7 times**.
  - **Settings → System → Developer options → turn ON "USB debugging"**.
  - Tap **Allow** on the popup that appears on your phone.
- Open a Command Prompt (Windows) or Terminal (Mac) **inside that unzipped
  platform-tools folder** (on Windows: open the folder, click the address
  bar, type `cmd`, press Enter).
- Run this exact command:
  ```
  adb shell pm grant com.parentguard.grayscaleguard android.permission.WRITE_SECURE_SETTINGS
  ```
- If it runs with no error, it worked. This is a **one-time** step per phone
  — it stays granted through restarts, and you'd only repeat it if you fully
  uninstall and reinstall the app.

## 7. Fix background timer reliability (Infinix/XOS specific)
The app will prompt you on first open to **"allow to ignore battery
optimizations"** — tap **Continue** → **Allow**. On Infinix phones (Transsion's
XOS software is known for aggressively killing background apps), also do:
- **Settings → Apps → Manage apps → Grayscale Guard → Battery** → **"No
  restrictions"**.
- **Settings → Additional settings → Privacy → Autostart** → turn **ON** for
  Grayscale Guard (exact naming varies by XOS version).
- In your recent-apps switcher, find the app's card and tap the **lock icon**
  so the system won't swipe it away.

## 8. Try it out
- Open the app, tap **"Turn Grayscale ON"** — whole screen should go true
  black & white immediately.
- **Settings** inside the app lets you set a PIN and the auto-timer minutes.
- Test the timer: set it to 1 minute, switch to another app, wait — it should
  trigger grayscale on its own.

## Troubleshooting
- **Actions tab shows "Get started with GitHub Actions"**: the workflow file
  wasn't detected — redo Step 4 using the web editor (don't try to
  drag-and-drop the `.github` folder, it's hidden and often gets skipped).
- **Button shows a permission popup / does nothing**: Step 6 wasn't run yet,
  or was run while a different phone was connected.
- **Timer doesn't fire in background**: double-check Step 7 — this is the
  most common cause on Infinix/Transsion phones specifically.
- **Cloud build fails (red ❌)**: click into the failed run, copy the red
  error text, and send it to me — I'll fix the code.

See `DEVLOG.md` for a running log of what's been tried and what's confirmed
working so far.

## Battery Efficiency
This app is designed to be very light on battery. It never runs a polling
loop — it only reacts to the screen turning on/off (a broadcast Android
sends for free) and one-shot scheduled alarms (Android wakes it at the exact
time, then it goes back to sleep). The "ignore battery optimizations"
permission exists purely so Android doesn't kill this lightweight listener —
not because the app itself uses meaningful power.

## Two Independent Timers
- **Auto-start** (Settings → Timer tab): turns grayscale ON automatically
  after the screen has been in normal color for a set amount of time
  (hours/minutes/seconds), with its own ON/OFF switch.
- **Session length** (Settings → Timer tab): turns color back ON
  automatically after grayscale has been running for a set amount of time —
  e.g. "only 20 minutes at a time." Also has its own ON/OFF switch. No PIN
  is asked for this automatic transition (only manual restores require the
  PIN).
- Settings is now split into **Timer** and **Security** tabs so the two
  don't crowd one screen.
