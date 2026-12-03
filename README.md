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

- An editable, six-day, machine-only Push / Pull / Legs plan repeated twice weekly, with Sunday as the rest day. Each movement shows its machine, sets, and rep range.
- A daily gym reminder 30 minutes before the selected session time (19:00 by default).
- On-device step tracking with a configurable 10,000-step goal, daily history, and a week-by-week graph with totals, averages, goal days, and best day. Background counting uses the phone step sensor and an ongoing notification; manual entries are available if the device has no compatible sensor.
- Water reminders every 60 minutes during active hours, with default quiet hours from 22:00 to 08:00. Settings includes a test notification.
- A daily hydration goal of 5,000 ml.
- Workout logging for weight, reps, completed sets, and previous-session reference.
- Personal records, an eight-week training-volume chart, and workout history.
- Daily to-do notes with optional notification reminders at the time you choose.
- Meal tracking with food search, portion sizes, calorie and macro totals, and available micronutrients. Nutrition search uses Open Food Facts; logged meals are stored on-device.
- JSON backup and restore in Settings. Restore merges records and keeps existing entries, including notes and meals.

Gym session time, water interval, quiet hours, hydration goal, and weight units can be changed in Settings. The gym alert arrives 30 minutes before the session. If Android exact-alarm access is unavailable, reminders use inexact alarms and may be delayed by the operating system. Step tracking stays in an ongoing notification while automatic tracking is enabled.

## Six-day machine plan

| Day | Focus | Movements (machine - sets x reps) |
| --- | --- | --- |
| Monday - Push A | Chest emphasis, shoulders, triceps | Flat Chest Press (Chest Press Machine) 3 x 8-12; Incline Chest Press (Incline Press Machine) 3 x 10-12; Chest Fly (Pec Deck Machine) 2 x 12-15; Shoulder Press (Shoulder Press Machine) 3 x 10-12; Lateral Raises (Lateral Raise Machine) 3 x 12-15; Triceps Pushdown (Cable Machine) 3 x 10-15; Overhead Triceps Extension (Cable Machine) 2 x 12-15. |
| Tuesday - Pull A | Back width, rear delts, biceps | Wide-Grip Lat Pulldown (Lat Pulldown Machine) 3 x 10-12; Neutral-Grip Pulldown (Lat Pulldown Machine) 3 x 10-12; Chest-Supported Row (Row Machine) 3 x 10-12; Reverse Fly (Reverse Pec Deck) 3 x 12-15; Biceps Curl (Biceps Curl Machine) 3 x 10-12; Hammer Curl (Cable Rope Machine) 2 x 12-15. |
| Wednesday - Legs A | Quads, calves, abs | Leg Press (Leg Press Machine) 3 x 10-12; Leg Extension (Leg Extension Machine) 3 x 12-15; Seated Leg Curl (Leg Curl Machine) 3 x 10-12; Hip Abduction (Hip Abductor Machine) 2 x 15; Calf Raises (Seated Calf Raise) 3 x 12-15; Abdominal Crunch (Ab Crunch Machine) 3 x 15; Rotary Torso (Torso Rotation Machine) 2 x 12 each side. |
| Thursday - Push B | Shoulder emphasis, upper chest, triceps | Shoulder Press (Shoulder Press Machine) 3 x 8-12; Lateral Raises (Lateral Raise Machine) 4 x 12-15; Reverse Pec Deck (Rear Delt Machine) 2 x 12-15; Incline Chest Press (Incline Press Machine) 3 x 10-12; Pec Deck Fly (Chest Fly Machine) 2 x 12-15; Triceps Pushdown (Cable Machine) 3 x 10-12; Triceps Extension (Triceps Extension Machine) 2 x 12-15. |
| Friday - Pull B | Back thickness, rear delts, biceps | Close-Grip Lat Pulldown (Lat Pulldown Machine) 3 x 10-12; Iso-Lateral Row (Row Machine) 3 x 10-12; Seated Cable Row (Cable Row Machine) 3 x 10-12; Straight-Arm Pulldown (Cable Machine) 2 x 12-15; Reverse Pec Deck (Rear Delt Machine) 2 x 12-15; Preacher Curl (Biceps Curl Machine) 3 x 10-12; Cable Biceps Curl (Cable Machine) 2 x 12-15. |
| Saturday - Legs B | Hamstrings, glutes, calves, abs | Lying Leg Curl (Leg Curl Machine) 3 x 10-12; Leg Press, feet slightly higher (Leg Press Machine) 3 x 10-12; Leg Extension (Leg Extension Machine) 2 x 12-15; Glute Kickback (Glute Kickback Machine) 3 x 12 each leg; Hip Adduction (Hip Adductor Machine) 2 x 15; Standing Calf Raise (Calf Raise Machine) 3 x 12-15; Abdominal Crunch (Ab Crunch Machine) 3 x 15; Abdominal Flexion (Ab Crunch Machine) 2 x 12-15. |

Warm up for 5-10 minutes. Rest 90-120 seconds after compound machine movements and 60-90 seconds after isolation movements. Use controlled reps and finish most sets with 1-3 reps in reserve. Once every set reaches the top of its rep range with good form, increase the load by the smallest available increment. After lifting, use an incline treadmill for 20-25 minutes at 3-6% incline, or optionally cycle for 10-15 minutes. Aim for 8,000-10,000 steps each day; Sunday is for recovery. The suggested routine is to run for 8-12 weeks and review progress every 2-4 weeks.

## Offline data and privacy

GlowUp stores workout, step, hydration, task, and meal records on the phone. Food search uses the Open Food Facts catalogue and needs an internet connection; recent logged foods and all saved records remain available offline. Food data can be incomplete and portion totals are estimates scaled from the source values. Search phrases are sent to Open Food Facts. GlowUp does not require an account. Uninstalling the app removes its local database, so export a backup first if you want to preserve your records.

## Build from source

Open this folder in Android Studio and set its Gradle JDK to Java 17. Or run this from PowerShell:

    .\gradlew.bat assembleDebug

The APK is written to app/build/outputs/apk/debug/app-debug.apk.
