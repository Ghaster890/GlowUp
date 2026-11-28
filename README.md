# GlowUp

**BUILD YOUR BEST SELF.**

## Download

**[Download GlowUp APK](https://raw.githubusercontent.com/Ghaster890/GlowUp/main/GlowUp.apk)**

GlowUp's source, documentation, and build files are in the [public GitHub repository](https://github.com/Ghaster890/GlowUp).

## Install

1. Download the APK using the link above.
2. Open the downloaded file on your Android phone and follow the install prompt. If asked, allow your browser or Files app to install apps.
3. Open GlowUp and allow notifications.
4. For reminders to arrive as close as possible to their scheduled time, enable exact alarm access from GlowUp's Settings on Android 12 and newer.

The APK is debug-signed for direct installation. It is not a Play Store release.

## What is included

- A six-day, machine-only Push / Pull / Legs / Upper / Lower / Full body starter plan, with Sunday as the rest day. The plan is editable.
- A daily gym reminder 30 minutes before the selected session time (19:00 by default).
- On-device step tracking with a configurable 10,000-step goal, daily history, and a week-by-week graph with totals, averages, goal days, and best day. Background counting uses the phone step sensor and an ongoing notification; manual entries are available if the device has no compatible sensor.
- Water reminders every 60 minutes during active hours, with default quiet hours from 22:00 to 08:00. Settings includes a test notification.
- A daily hydration goal of 5,000 ml.
- Workout logging for weight, reps, completed sets, and previous-session reference.
- Personal records, an eight-week training-volume chart, and workout history.
- JSON backup and restore in Settings. Restore merges records and keeps existing entries.

Gym session time, water interval, quiet hours, hydration goal, and weight units can be changed in Settings. The gym alert arrives 30 minutes before the session. If Android exact-alarm access is unavailable, reminders use inexact alarms and may be delayed by the operating system. Step tracking stays in an ongoing notification while automatic tracking is enabled.

## Offline data and privacy

GlowUp stores workout and hydration records on the phone and does not require an account or internet access. Uninstalling the app removes its local database, so export a backup first if you want to preserve your records.

## Build from source

Open this folder in Android Studio and set its Gradle JDK to Java 17. Or run this from PowerShell:

    .\gradlew.bat assembleDebug

The APK is written to app/build/outputs/apk/debug/app-debug.apk.
