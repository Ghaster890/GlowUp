# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

delegated by the user: native Android app built with Java, Android Views, and SQLite. Workouts, hydration, notes, meal logs, and settings are stored locally; online food search is an optional network feature.

## Users

The app owner, using GlowUp at the gym and through the day to follow a machine-based six-day training routine, log sets, manage daily tasks and reminders, track meals, and keep hydration on track.

## Product Purpose

GlowUp helps the user follow a consistent strength and hydration routine, keep daily tasks visible, track food intake, record workouts locally, and review personal progress over time.

## Positioning

A private, offline-first fitness log organized around the user's machine-only six-day schedule, with hydration, daily task reminders, and meal tracking. Food lookup is online; saved records remain local.

## Operating Context

The user checks today's session before the gym, logs sets between exercises, captures tasks and reminder times, records meals and water through the day, and reviews progress. Saved records and recent food choices remain useful offline; food catalogue search requires internet access.

## Capabilities and Constraints

- Android application with an installable APK.
- Workout history, set details, hydration entries, daily tasks, meal records, preferences, and plan data stored locally.
- Six machine-only training days per week using the user's Push A, Pull A, Legs A, Push B, Pull B, Legs B routine. Each exercise stores its machine, set count, and rep range; Sunday is the rest day.
- Daily gym reminder 30 minutes before the selected session time (19:00 by default).
- On-device step counter with a configurable 10,000-step daily goal, daily history, previous-week navigation, and weekly totals, averages, goal days, and best day. Background tracking uses the Android step sensor and a persistent notification; manual entries work when a device has no compatible sensor.
- Hydration reminders every 60 minutes during active hours, with default quiet hours from 22:00 to 08:00 and a test notification in Settings; interval, quiet hours, and 5,000 ml target can be changed.
- Hevy-inspired workout logging, personal records, and progress charts.
- Local backup and export/restore for the user's records, including tasks and meals.
- Meal search uses the Open Food Facts API; nutrient completeness depends on the matching food record and entered portion. The phrase searched is sent to that service.
- No account, cloud sync, or analytics.
- Notification delivery depends on the user allowing notifications and the Android device's alarm and battery settings.

## Brand Commitments

- Product name: GlowUp.
- Tagline: BUILD YOUR BEST SELF.
- Dark theme with neon green as the accent.
- Six-day machine-only PPL A/B training schedule, a 19:00 default gym session with an 18:30 daily reminder, 60-minute water reminders, and a 5,000 ml daily hydration goal.

## Evidence on Hand

The app name, tagline, theme, training split, reminders, goals, and core requirements come from the user's specification and linked chat. The app must not present fabricated workout or step history as real user data.

## Product Principles

- Keep the core workout and hydration flows available offline.
- Make set logging quick and reliable between exercises.
- Keep personal records on the device and make them exportable.
- Make reminders useful and configurable without blocking the user.
