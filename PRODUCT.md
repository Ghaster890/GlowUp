# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

delegated by the user: native Android app built with Java, Android Views, and SQLite so workouts, hydration, and settings work offline without an account or network service.

## Users

The app owner, using GlowUp at the gym and through the day to follow a machine-based six-day training routine, log sets, and keep hydration on track.

## Product Purpose

GlowUp helps the user follow a consistent strength and hydration routine, record each workout locally, and review personal progress over time.

## Positioning

A private, offline-first training log organized around the user's machine-only six-day schedule, with hydration tracking and timed reminders in the same app.

## Operating Context

The user checks today's session before the gym, logs sets between exercises, and records water throughout the day. The app must remain useful without internet access and keep touch actions practical on a phone.

## Capabilities and Constraints

- Android application with an installable APK.
- Workout history, set details, hydration entries, preferences, and plan data stored locally.
- Six machine-only training days per week using the user's Push A, Pull A, Legs A, Push B, Pull B, Legs B routine. Each exercise stores its machine, set count, and rep range; Sunday is the rest day.
- Daily gym reminder 30 minutes before the selected session time (19:00 by default).
- On-device step counter with a configurable 10,000-step daily goal, daily history, previous-week navigation, and weekly totals, averages, goal days, and best day. Background tracking uses the Android step sensor and a persistent notification; manual entries work when a device has no compatible sensor.
- Hydration reminders every 60 minutes during active hours, with default quiet hours from 22:00 to 08:00 and a test notification in Settings; interval, quiet hours, and 5,000 ml target can be changed.
- Hevy-inspired workout logging, personal records, and progress charts.
- Manual sleep logging from bedtime and wake time, with an adjustable duration goal and weekly history. Duration is derived from entered times; sleep stages are not measured.
- Local backup and export/restore for the user's records.
- No account, cloud sync, analytics, or network dependency is specified.
- Notification delivery depends on the user allowing notifications and the Android device's alarm and battery settings.

## Brand Commitments

- Product name: GlowUp.
- Tagline: BUILD YOUR BEST SELF.
- Dark theme with neon green as the accent.
- Six-day machine-only PPL A/B training schedule, a 19:00 default gym session with an 18:30 daily reminder, 60-minute water reminders, and a 5,000 ml daily hydration goal.

## Evidence on Hand

The app name, tagline, theme, training split, reminders, goals, and core requirements come from the user's specification and linked chat. The app must not present fabricated workout, sleep, or step history as real user data.

## Product Principles

- Keep the core workout and hydration flows available offline.
- Make set logging quick and reliable between exercises.
- Keep personal records on the device and make them exportable.
- Make reminders useful and configurable without blocking the user.
