<p align="center"><img src="docs/logo.png" width="128" alt="Rally logo"></p>

# Rally

**Lift. Log. Level up.** A fast, bright workout tracker for Android. Log an exercise in a few taps, see what you lifted last time, and get a nudge to beat it. Your workout data stays on your phone unless you choose to export or share it.

**[⬇ Download the latest APK](https://github.com/amishpatel0423/rally/releases/latest)** (Android 8.0 or newer). On the phone, open the APK and allow **Install unknown apps** when asked. See [section 3.3](#33-install).

### New in 1.5

- **Blood pressure**: on **Progress**, tap **Take a reading** and enter up to 3 readings (systolic, diastolic, optional pulse) taken a minute apart. Rally saves the average, colour-codes it with the AHA/ACC ranges (Low, Normal, Elevated, High stage 1 or 2, Very high) and charts systolic and diastolic over time. Add your age in **Settings › Health** to see which ranges apply to you. **Set reminders** (on the card, or **Settings › Health**) nudges you at the times and days you pick, morning and evening by default; tapping the notification opens the reading form. It's a guide, not medical advice.
- **Habit calendar**: a month view of your habits. See every habit together (a filled day means everything was done, a ring means some was) or pick one habit to see its done, part-way and missed days, this month's completion, current streak and best streak. Tap a day to see what you did, or tick off a habit you forgot to log. Open it from **Plan › Habits › Calendar** or the calendar icon on the Habits card on Today.

### New in 1.3

- **Habits with reminders**: build habits like meditating, reading or drinking water. Choose the days, how many times a day counts as done, and when to be reminded: at set times or every few hours between two times. Tick them off on Today, or tap **Done** on the reminder itself. Streaks keep count.
- **Edit your physio exercises**: in **Plan › Physio exercises**, add, edit, reorder or remove the exercises on your daily physio checklist.

### New in 1.2

- **Dark mode**: in **Settings › Appearance**, choose System, Light or Dark.
- **Music bar at the top of Today**: bigger, with the song, cover and large controls. Tap it to open YouTube Music.
- **Rest day** option in **Switch session**, for when a training day becomes a rest day.
- **Finish workout** button: marks the exercises you didn't get to as skipped, stops the rest timer and shows a summary.

### New in 1.1

- **Exercise database**: 876 exercises with photos, muscles, equipment and step-by-step instructions, from the public-domain [Free Exercise DB](https://github.com/yuhonas/free-exercise-db). Search them in **Plan › Exercise library › All exercises**, or from any "Add exercise" picker, and add them to a session in one tap.
- **Up next**: Today predicts the next exercise. It uses your plan order and the order you actually did that session the last few times.
- **Music card**: shows the song, artist and album cover of whatever is playing (YouTube Music, Spotify and others), with play/pause, next and previous, plus a shortcut to open YouTube Music.
- **Ask Claude**: chat with Claude about your progress, using your plan and the last 8 weeks of workouts. You need your own API key from console.anthropic.com. **Send summary to Claude app** shares the same summary as text and needs no key.
- **Two widgets**: the Today widget resizes to show the week strip, what's up next and the rest of the session. A new **Rally calendar** widget shows the month, coloured by session.
- **Location**: save your gym's location, and Today shows "At the gym" when you're there. You can also tag each workout with where it happened.
- **Import past workouts**: load history from a **Strong**, **Hevy** or Rally CSV export (**Settings › Backup › Import past workouts**).
- **New logo.**

- **Today**: your scheduled session, with last time and today's suggested weight on every exercise, a progress ring, a warm-up reminder and a daily physio checklist.
- **Log sheet**: weight and reps steppers (2.5 lb steps), prefilled from last time. Typing a weight in Set 1 copies it to the other sets. Also has notes, a "This hurt" flag, Skip, and swap suggestions.
- **History**: a list or a calendar. Edit or delete any entry, with Undo. The calendar marks planned workouts with a ring in the session's colour, and an **Up next** card lists your next five sessions.
- **Progress**: charts of top-set weight and estimated 1RM, your personal records, a weekly summary, and an optional body-weight and waist log.
- **Exercise visuals**: every exercise shows start and end photos plus a front and back body map of the muscles it works, in the Log sheet, on Today, and in **Plan › Exercise library**.
- **Plan**: edit the four sessions (drag to reorder, change targets), and choose fixed weekdays or a rotating every-other-day schedule.
- **Extras**: confetti on new PRs, a rest timer, workout reminders, a home-screen widget, and JSON or CSV backup.

---

## 1. Run it on your phone from Android Studio

You need the following:

- **Android Studio**, the current stable release. It includes the right JDK, so you don't need to install Java separately.
- An Android phone running **Android 8.0 or newer**, plus a USB cable.

Steps:

1. **Open the project.** In Android Studio, choose **File › Open**, select the `Rally` folder, and wait for Gradle sync to finish.
   - If Android Studio asks to install **Android SDK Platform 37.1** (or build tools), click **Install**. The app *targets* Android 15 (API 35), but current Jetpack Compose libraries need the newest SDK to compile.
2. **Turn on Developer options on the phone.** Go to **Settings › About phone** and tap **Build number** seven times. On Pixel phones, Build number is under **Settings › About phone › Build number**. On Samsung phones it's under **Settings › About phone › Software information**.
3. **Turn on USB debugging.** Go to **Settings › System › Developer options** and switch on **USB debugging**.
4. **Connect the phone** with a USB cable. When the phone asks **"Allow USB debugging?"**, tick **Always allow from this computer** and tap **Allow**.
5. **Run the app.** In Android Studio, pick your phone in the device drop-down in the toolbar, then click **Run ▶** (or press Shift+F10). Rally installs and opens on the phone.

> Tip: to see the charts and History straight away, open **Settings (tap your avatar) › Design system › Load sample workouts**. This adds six weeks of example data and only appears in debug builds.

**Wireless debugging** works too, on Android 11 and newer: go to **Developer options › Wireless debugging**, then in Android Studio open the device drop-down and choose **Pair Devices Using Wi-Fi**.

---

## 2. Set up Google sign-in (Google Cloud Console)

Rally uses Google only for your name, photo and email: the "Hi, <name>" greeting, the avatar, and the account shown on backups. The app works fully without it. If sign-in isn't set up, the welcome screen shows a friendly message and a **Continue without signing in** link.

Sign-in needs **two OAuth clients** in one Google Cloud project:

- An **Android** client, which tells Google your app is allowed to ask for sign-in.
- A **Web** client, whose ID the app sends with the sign-in request.

### 2.1 Get your SHA-1 fingerprints

Open a terminal in the `Rally` folder. Android Studio's **Terminal** tab works fine. Then run:

```bash
./gradlew signingReport          # macOS / Linux / Git Bash
.\gradlew signingReport          # Windows PowerShell
```

Look for the `Variant: debug` section and copy the **SHA1:** line, for example `SHA1: 5E:8F:16:...`.

If you set up a release keystore (see section 3), the `Variant: release` section shows a **different** SHA-1. You'll need that one too.

### 2.2 Create the project and consent screen

1. Go to <https://console.cloud.google.com/> and create a project, for example "Rally". Make sure it's selected in the project picker at the top.
2. Open **APIs & Services › OAuth consent screen**. Newer consoles call this **Google Auth Platform**. Click **Get started**.
   - **App name**: Rally. **User support email**: your Gmail address.
   - **Audience**: **External**.
   - **Contact information**: your email. Agree to the policy and click **Create**.
3. Under **Audience › Test users**, click **Add users** and add your own Gmail address. While the app is in "Testing", only test users can sign in, which is all you need for a personal app.

### 2.3 Create the Android client (once per SHA-1)

1. Go to **Clients** (or **Credentials › Create credentials › OAuth client ID**) and click **Create client**.
2. **Application type**: **Android**.
3. **Package name**: `com.rally.tracker`
4. **SHA-1 certificate fingerprint**: paste the **debug** SHA-1 from step 2.1, then click **Create**.
5. If you build a release APK with your own keystore, repeat these steps with the **release** SHA-1.

### 2.4 Create the Web client and add its ID to the app

1. Click **Create client** again and choose **Application type: Web application**. Name it "Rally web". You don't need any redirect URIs. Click **Create**.
2. Copy the **Client ID**. It looks like `1234567890-abc123.apps.googleusercontent.com`.
3. Open `local.properties` in the project root. This file is never committed. Add or replace this line:

   ```properties
   GOOGLE_WEB_CLIENT_ID=1234567890-abc123.apps.googleusercontent.com
   ```

4. Rebuild and run. The ID reaches the code as `BuildConfig.GOOGLE_WEB_CLIENT_ID`; it's never hard-coded.

### 2.5 Turn on Google Drive backup (optional)

**Settings › Google Drive** keeps a copy of your data in your own Google Drive. It uses the same Android client as sign-in, plus two more steps in the same Cloud project:

1. Go to **APIs & Services › Library**, search for **Google Drive API** and click **Enable**.
2. Go to **Google Auth Platform › Data access**, click **Add or remove scopes**, and add `https://www.googleapis.com/auth/drive.appdata` ("See, create, and delete its own configuration data in your Google Drive"). Click **Save**.

Rally only gets the hidden app folder. It can't see any other files in your Drive, and the backup doesn't show up in your Drive's file list.

**Troubleshooting**

- **"No Google account is available on this phone"**: add a Google account in the phone's Settings first.
- **Sign-in fails with a "developer console" or `[28444]` error**: the SHA-1 or package name in the Android client doesn't match the APK you installed. A debug build and a release build each need their own Android client. New clients can take a few minutes to start working.
- **"This app is blocked" or an "access_denied" error**: add your Gmail address under **Audience › Test users**.

---

## 3. Build a release APK and install it directly

### 3.1 Create a signing key (one time)

```bash
keytool -genkeypair -v -keystore rally-release.jks -alias rally -keyalg RSA -keysize 2048 -validity 10000
```

Keep `rally-release.jks` and its passwords safe. Android only installs updates that are signed with the same key.

Then create `keystore.properties` in the project root, next to `local.properties`. It's ignored by git.

```properties
storeFile=rally-release.jks
storePassword=your-store-password
keyAlias=rally
keyPassword=your-key-password
```

If there's no `keystore.properties`, release builds are signed with your local **debug** key. That's fine for trying things out, but a phone can't update from a debug-signed APK to a properly signed one without uninstalling first.

### 3.2 Build

```bash
./gradlew assembleRelease        # .\gradlew assembleRelease on Windows PowerShell
```

The APK is written to `app/build/outputs/apk/release/app-release.apk` (about 15 MB, minified with R8; most of it is the Claude SDK and the exercise database).

### 3.3 Install

- **With USB debugging on:** `adb install -r app/build/outputs/apk/release/app-release.apk`
- **Without a computer:** copy the APK to the phone (Drive, email or USB), open it in the Files app, and allow **Install unknown apps** for that app when asked.

If you set up Google sign-in, add the **release** SHA-1 as a second Android OAuth client (section 2.3).

---

## 4. Where your data lives, and how backup and restore work

| What | Where |
|---|---|
| Workouts, plan, schedule, body log, blood pressure, physio exercises and checks, habits | Room (SQLite) database `rally.db` in the app's private storage |
| Profile (name, email, photo URL, Google ID) and settings (units, rest timer, reminders) | Jetpack DataStore, `files/datastore/rally_prefs.preferences_pb` |
| Claude API key, saved gym location | Private SharedPreferences `rally_device`. These are **not** included in Android backups or JSON exports. |
| Unsaved Log sheet input, Drive backup switch and last backup time | Private SharedPreferences `rally_log_drafts` and `rally_drive`, also left out of backups |

Rally has no server of its own. The Google profile is only used for display. The app goes online only for the following:

- **Exercise photos** for database exercises, which load from GitHub (raw.githubusercontent.com).
- **Ask Claude**: only when you send a question. It sends your question, your plan and the last 8 weeks of workouts to the Anthropic API, using your own key.
- **Place names** for location tagging, which come from Android's built-in geocoder. Location is checked only while Rally is open; there is no background tracking.
- **Google Drive backup**, when you turn it on: uploads your backup file to the hidden app folder in your own Drive.

**Google Drive backup (recommended).** Turn on **Settings › Google Drive › Back up to Google Drive** (set up in section 2.5). The phone stays the main copy, so Rally works fully offline. About two minutes after anything changes, Rally uploads `rally-backup.json` (the same format as the manual JSON export) to the hidden app folder in your Drive, as soon as you're online. The settings row shows when it last backed up.

- **New phone**: sign in with Google and Rally offers to restore from Drive. Or turn on Drive backup in Settings: if Rally finds a backup there, it asks whether to **Merge** it, **Replace** this phone's data with it, or **Keep this phone's** (which makes this phone's data the new backup).
- There's one backup per Google account, and each upload replaces it. It's a backup, not live sync. If you log on two phones at once, the one that uploads last wins.
- The Drive switch is stored on the phone only (SharedPreferences `rally_drive`), so a new phone never uploads over your backup before asking.

**Android Auto Backup (fallback).** Rally also turns on Android Auto Backup for the database and DataStore. Android uploads it to your Google account's backup storage, usually about once a day when the phone is idle, charging and on Wi-Fi. When you set up a new phone with the same Google account, or reinstall Rally, the data is restored automatically. Check that **Settings › System › Backup › Backup by Google One** is on.

To test it right away with USB debugging on:

```bash
adb shell bmgr backupnow com.rally.tracker
```

**Manual backup.** Go to **Settings › Backup**:

- **Export backup**: saves one JSON file, `rally-backup-YYYY-MM-DD.json`, wherever you choose: Downloads, Google Drive, and so on. It contains the schema version, sessions, exercises, schedule, every workout, entry and set, the body log, blood pressure readings, physio exercises, habits and their history, and your settings (including your age, if you added it).
- **Import backup**: pick a JSON file and Rally shows a preview, for example "142 entries, last workout Dec 3". Then choose:
  - **Merge** adds anything missing and skips duplicates. It matches rows by UUID and also skips an exercise that's already logged on the same date. Your current plan is kept.
  - **Replace** wipes this phone's data and restores the backup exactly, after a confirmation.
- **Export CSV**: one row per set, with the columns `date, session, exercise, set_number, weight_lb, reps, seconds, rpe, pain, note`.
- **Import past workouts (CSV)**: reads Strong, Hevy and Rally CSV exports, or any CSV with date, exercise, weight and reps columns. It converts kg to lb, skips warm-up sets, and matches exercise names to your exercises first, then to the exercise database, and creates any that are new. It only adds workouts that aren't already there.

All of these use Android's file picker (the Storage Access Framework), so Rally never asks for storage permissions.

Weights are always stored in pounds and converted for display when you choose kg.

---

## 5. Using the app

- **Logging**: tap an exercise card, adjust the numbers if needed, and tap **Save**. **Use suggested** fills in today's progression target.
- **Progression rule**: if every set hit the target reps and wasn't flagged as painful, the suggestion is **+5 lb** for squats, deadlifts and leg press, or **+2.5 lb** for everything else. If any set fell short, it repeats the same weight. Bodyweight exercises get +1 rep and timed ones get +5 seconds. After a "This hurt" flag, it suggests the same or a lighter weight, with a note.
- **Personal records**: a set is a PR if its weight beats your previous best for that exercise, or matches the best weight with more reps. A PR triggers a grape confetti burst and a "New PR!" pill. Turning on Android's **Remove animations** setting skips the confetti.
- **Rest timer**: starts after each save (60, 90 or 120 seconds, set in Settings). It shows as a pill at the bottom of the screen. If you leave the app, it becomes a countdown notification and buzzes when your rest is up.
- **Reminders**: in Settings › Workout reminder, pick a time (default 4:00 PM). The reminder only fires on scheduled training days when nothing has been logged yet.
- **Widgets**: long-press the home screen, choose **Widgets**, search for "Rally", and drag a widget onto the home screen.
  - **Rally** (4 × 3) shows today's session and what's up next. Make it taller to see this week's strip, or narrower for a compact view. Tap an exercise to jump straight into its Log sheet. On rest days it shows the physio checklist, and you can tick items off from the widget.
  - **Rally calendar** (4 × 4) shows the month, with trained days filled in and planned days tinted in the session's colour.
- **Switching sessions**: **Switch session** on the session card changes today's workout. Choose **Rest day** to take the day off. On a rest day, **Train anyway** picks a session.
- **Finish workout**: appears once you've logged something. Any planned exercise you haven't logged is marked skipped. You can still log it later that day. When everything is done or skipped, a **Workout complete** card shows your exercises, sets and PRs.
- **Blood pressure**: on **Progress**, scroll to **Blood pressure** and tap **Take a reading**. Sit quietly for 5 minutes first, then take 3 readings about a minute apart. Only reading 1 is required. The card shows the latest average with its category and what it means, tap **What's healthy?** for the full table, and the chart tracks systolic (red) and diastolic (blue). For adults the healthy range is the same at any age. Your age changes the guidance under 13 (children's ranges depend on height, so ask a pediatrician) and at 65 and over (a note on the usual target of under 130/80).
- **Blood pressure reminders**: tap **Set reminders** on the Blood pressure card, or go to **Settings › Health › Blood pressure reminders**. Pick up to 4 times a day and which days. A reminder is skipped if you logged a reading in the 2 hours before it. Tap **Log reading** on the notification to go straight to the form. Allow on-time reminders if asked, or Android may deliver them a few minutes late.
- **Habits**: go to **Plan › Habits**, or tap **Add** or **Manage** on the Habits card at the bottom of Today. Pick an idea (Meditate, Read, Drink water, Walk, Journal, Stretch) or tap **New habit**. Then set:
  - **Which days**: every day, weekdays, or any days you pick.
  - **Times a day**: 1 for a simple tick, or more for things you count, like 8 glasses of water. Each tap adds one.
  - **Reminders**: **At set times** (add as many times as you like), **Repeat** (for example every 2 hours from 9:00 AM to 9:00 PM), or **Off**.
  - **Calendar**: **Habits › Calendar**, or the calendar icon on the Today card, shows the month. **All habits** fills a day when everything due was done and draws a ring when only some was. Pick a habit to see just that one, with its streak and best streak. Tap any past day to tick off something you forgot.

  A reminder is skipped if the habit is already done that day. Tap **Done** on the notification to tick it off without opening Rally. Reminders keep working after a restart. On Android 12 and newer, tap **Allow** on the "Remind me on time" card so reminders arrive on the minute; without it Android may deliver them up to 10 minutes late.
- **Physio exercises**: **Plan › Physio exercises** holds your daily checklist. Tap an exercise to edit or remove it, use the arrows to reorder, and tap **Add physio exercise** for a new one. The checklist shows on Today and on the widget on rest days.
- **Dark mode**: go to **Settings › Appearance › Theme**. **System** follows the phone's dark mode.
- **Up next**: the card under the session card is Rally's guess at your next exercise. Tap it to log that exercise.
- **Music**: the music bar at the top of Today controls whatever app is playing media. Tap the song area to open YouTube Music. Tap **Show the song and cover** once and turn on notification access for Rally. Android needs this before any app can see what another app is playing. Rally only reads the current song from it; it never reads, stores or acts on your notifications. Without access, the buttons still work but the card can't show the song. YouTube Music and Spotify send album covers. The YouTube video app doesn't send one, so the card shows a music note instead.
- **Ask Claude**: go to **Settings › Claude** to paste an API key, then tap **Ask Claude about my training**. You can also open it from the card on Progress. Usage is billed to your Anthropic account. The key stays on the phone.
- **Location**: go to **Settings › Location**. **Set my gym to where I am now** saves the spot, and Today then shows "At the gym" within about 200 m of it. **Tag workouts with location** records "Gym" or the town on each workout day, which you can see in History.

---

## 6. For developers

```bash
./gradlew testDebugUnitTest   # JVM tests (Robolectric): progression, PRs, schedules, units, DAO/repository,
                              # backup round-trip, CSV export and import, exercise database, next-exercise
                              # prediction, Claude summary, and a Compose UI test of the log flow
./gradlew lintDebug           # Android lint (currently clean)
```

**Stack**: Kotlin, Jetpack Compose with Material 3, MVVM with StateFlow, Room (KSP), DataStore, Hilt, Navigation Compose (type-safe routes), Credential Manager with Sign in with Google, Coil, Vico charts, Glance widgets, WorkManager, kotlinx.serialization, and the Anthropic Java SDK (`claude-opus-5-5`).

**Layout**

```
app/src/main/java/com/rally/tracker/
  data/        Room entities and DAOs, repositories, DataStore settings, backup (JSON/CSV), seed plan
  domain/      Pure logic: progression, PR detection, schedule resolution, units, progress stats
  ui/          Compose screens (today, log, history, progress, plan, settings, welcome), theme, components
  widget/      Glance home-screen widget
  notifications/  Rest timer and reminders
  auth/        Google sign-in
app/schemas/   Exported Room schemas (one JSON per database version)
```

**Database migrations**: the schema is exported to `app/schemas`. Destructive migration is never enabled. When you change an entity, bump `RallyDatabase.VERSION` and add a `Migration` to `RallyDatabase.MIGRATIONS`.

**Notes on the requested stack**

- `compileSdk` is **37.1**, because the current Compose and AndroidX releases require it to compile. `targetSdk` is **35** and `minSdk` is **26**, as specified, so runtime behaviour follows Android 15.
- Kotlin is **2.4.21**, not 2.5.0. Hilt 2.61 can't yet read Kotlin 2.5 metadata.
- The `textSecondary` token `#8E8E93` is kept for icons, but secondary *text* uses `#6C6C70`. The original grey is only 3.3:1 against white, and the spec requires 4.5:1. Text drawn in an accent colour uses a darker "ink" shade of that accent for the same reason.
- The rest timer asks for the optional exact-alarm permission. Without it, the end-of-rest buzz may arrive a little late when the screen is off.

The bundled Inter font (`res/font`) is licensed under the SIL Open Font License 1.1.

Exercise photos (`res/drawable-nodpi/ex_*.webp`) and muscle data come from the [Free Exercise DB](https://github.com/yuhonas/free-exercise-db), which is public domain (The Unlicense). The mapping from each Rally exercise to its photos and muscles is in `ui/exercise/ExerciseCatalog.kt`. Side-lying adductor raise and Bird dog have no photo, so they show only the body map. The full database (`assets/exercise_db.json`) comes from the same source, and its photos load from that repository.
