# MedReminder

Offline, single-device medication reminder app for an elderly, low-tech-literacy
primary user, with a hidden PIN-protected Caregiver Mode. Built from the
implementation plan (`MedReminder-Implementation-Plan.md`).

**Stack:** Kotlin · minSdk 26 / target 34 · Room · Coroutines · AlarmManager
exact alarms · WindowManager overlay · built-in TTS (bn-BD default) ·
Foreground Service · XML + ViewBinding. No network, no accounts, no analytics
SDKs — everything on-device.

## Building

The Gradle wrapper is intentionally not bundled. Easiest path:

1. Open the project folder in **Android Studio** (Koala or newer) — it will
   provision Gradle/AGP 8.5.2 automatically.
2. Let it sync, then Run on a device with **API 26+** (a real device is
   strongly recommended — overlays, exact alarms, and lock-screen behavior
   don't reproduce well on emulators).

CLI alternative: `gradle wrapper --gradle-version 8.7 && ./gradlew assembleDebug`.

> ⚠️ This source was written in an environment without an Android SDK, so it
> has **not been compiled**. The resource/id cross-references were verified
> mechanically, but expect the usual handful of first-build fixes.

## How it works (short version)

- `AlarmScheduler` arms one `setExactAndAllowWhileIdle` alarm per
  (medicine, time-of-day). Exact alarms are one-shot, so `AlarmReceiver`
  re-arms +24h on every fire, inserts a `PENDING` `DoseEvent`, and starts
  `ReminderService`.
- `ReminderService` (foreground) **drains the DB instead of trusting
  in-memory state**: each pass surfaces the oldest immediately-eligible
  PENDING/SNOOZED dose, or waits for the soonest snooze window. This makes it
  self-healing after process death and queues simultaneous medicines one at a
  time.
- The reminder screen is a `TYPE_APPLICATION_OVERLAY` view (not an Activity):
  photo, name, dose, TTS announcement, looping alarm sound, and two buttons —
  "I took it ✅" / "Remind me later ⏰". BACK is swallowed.
- Un-answered repeats count toward the snooze budget, so a dose on a silent
  phone terminates at `MISSED` instead of ringing forever
  (default: 10-min interval × 3 → missed after ~40 min).
- `ScreenUnlockReceiver` (runtime-registered `ACTION_USER_PRESENT`) restarts
  the service on unlock if anything is still pending — the overlay cannot
  draw over the keyguard, so this is the lock-screen net. `MainActivity.onResume`
  is a second net. `BootReceiver` re-arms everything after reboot.
- Caregiver Mode: 3-second press on the app title → 4-digit PIN (salted
  SHA-256) → medicine CRUD, analytics (today summary, month heatmap,
  avg-delay insight, history), settings (TTS language bn/en, PIN change with
  offline recovery word, battery exemption).

## Permission rationale

| Permission | Why |
|---|---|
| `SYSTEM_ALERT_WINDOW` | The reminder overlay **is** the product. Hard-required at setup. |
| `SCHEDULE_EXACT_ALARM` + `USE_EXACT_ALARM` | Dose times must be exact. `USE_EXACT_ALARM` is the non-revocable grant Play allows for alarm/medication apps; the other is kept for OEM quirks. Drop one before a Play submission if review complains. |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | The service loops an alarm sound; `mediaPlayback` is the closest honest FGS type. `specialUse` (+ property declaration) is the alternative if Play review pushes back. |
| `USE_FULL_SCREEN_INTENT` | Notification fallback path when the overlay/FGS is unavailable. |
| `POST_NOTIFICATIONS` | FGS notification + fallback alerts (API 33+). |
| `RECEIVE_BOOT_COMPLETED` | Re-arm alarms after reboot. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Aggressive OEM battery savers kill reminder apps; requested once at setup. Play policy restricts this — fine for sideloading, justify or drop for a store release. |

## Known limitations / deliberate cuts

- **Lock screen:** `TYPE_APPLICATION_OVERLAY` cannot cover the keyguard. The
  unlock receiver + full-screen-intent notification are the mitigation, and
  the unlock receiver only exists while the process is alive (the foreground
  service keeps it alive during the pending window, which is when it matters).
- **Photo input** is gallery-only via the system Photo Picker (no permission
  needed). Direct camera capture (FileProvider + TakePicture) is a small,
  well-scoped TODO.
- **Launcher icon** reuses the `ic_pill` vector; generate a proper adaptive
  icon set before shipping.
- **Times per medicine** capped at 100 by the alarm request-code scheme
  (`medicineId * 100 + timeIndex`) — irrelevant in practice.
- Today-screen slots match recorded events within ±30 min; doses added after
  their time today show as "upcoming" until tomorrow's alarm.

## Test checklist (mirrors plan §10 build order)

1. **Data:** add/edit/delete medicines in Caregiver Mode; kill app; data persists.
2. **Alarms:** set a dose 2 min out; watch logcat for `AlarmReceiver`; confirm a
   PENDING `DoseEvent` row and that the alarm re-arms for +24h.
3. **Overlay path:** alarm fires → full-screen overlay over another app, TTS in
   Bengali, looping sound; BACK does nothing; "I took it" → TAKEN; "Remind me
   later" → returns after the interval; exceed max snoozes → MISSED.
4. **Two medicines, same time:** they queue sequentially, never stack.
5. **Lock-screen net:** let an alarm fire while locked, wait, unlock → overlay
   reappears. Also test with the app force-stopped → notification fallback.
6. **Reboot:** reboot with a dose scheduled → alarm still fires.
7. **Home screen:** status icons update; tapping a card replays TTS; hidden
   3-sec title press → PIN → caregiver hub; wrong PIN rejected; recovery-word
   flow resets the PIN.
8. **Analytics:** heatmap colors (green/yellow/red/gray), today summary states,
   avg-delay text, month navigation.
9. **Hostile-environment pass:** battery saver on, Do Not Disturb, app swiped
   from recents — reminders must still land (this is where OEM battery
   exemption earns its keep).
# med-reminder
