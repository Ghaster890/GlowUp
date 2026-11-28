# GlowUp

**BUILD YOUR BEST SELF.**

GlowUp is a native Android workout and hydration tracker. Workouts, sets, personal records, and water entries are stored on the device. The app does not need an account or internet access.

## Install the APK

The installable debug APK is GlowUp.apk in this folder. The same file is also available at app/build/outputs/apk/debug/app-debug.apk.

1. Copy GlowUp.apk to your Android phone, for example over USB.
2. Open it from the phone's Files app and choose Install.
3. If Android asks, allow installs from Files for this installation.
4. Allow notifications when GlowUp asks. On Android 12 and newer, open Settings → Exact alarm access in GlowUp if you want reminders delivered as close as possible to their set time.

The APK is debug-signed for direct installation. It is not a Play Store release.

## Included defaults

- A six-day, machine-only Push / Pull / Legs / Upper / Lower / Full body plan, with Sunday as rest day. The exercise split is an editable starter plan.
- Daily gym reminder at 19:00.
- Water reminders every 60 minutes during the default 08:00–22:00 active window.
- Daily hydration goal of 5,000 ml.
- Workout logging with weight, reps, set completion, and previous-session reference.
- Personal records, an eight-week training-volume chart, and recent workout history.
- JSON backup and restore from Settings. Restore merges records and keeps existing entries.

Change reminder times, the water interval, quiet hours, goal, and weight units in Settings. The app schedules inexact alarms if Android exact-alarm access is unavailable, so delivery may be delayed by the operating system.

## Build from source

Open this folder in Android Studio, set its Gradle JDK to Java 17, then run the assembleDebug task. From PowerShell:

    .\gradlew.bat assembleDebug

The APK is written to app/build/outputs/apk/debug/app-debug.apk.

GlowUp requests notification and alarm permissions only for its reminders. It does not request network access. Uninstalling the app removes its local database, so export a backup first if you want to preserve records.
