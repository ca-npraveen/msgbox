# Progress

## 2026-12-07 — Kickoff

- Extracted the starter kit and reviewed the specification, phase instructions, sender map, and nine fixture cases.
- Found a local JDK and Android SDK. The Inbox Sorter Android Studio template and its Gradle wrapper are still pending, so project versions and the baseline build could not be verified.
- Phase 0 is next. Inspect the generated template and confirm the Kotlin and KSP pairing before editing Gradle files.

## 2026-12-07 — Phase 0 complete

- Generated the official Empty Activity Compose template with application ID `com.inboxsorter.app`. It uses AGP 9.0.1, Kotlin catalog version 2.3.20, Compose BOM 2026.03.01, compile and target API 37, and minimum API 29.
- Added the approved KSP 2.3.13 through the version catalog. Wired the application container and Room, exported the v1 schema, and added the Messages, Reminders, and Finance tabs with light and dark themes.
- `gradlew.bat assembleDebug testDebugUnitTest lintDebug` succeeded. Lint reported 0 errors and 16 warnings. The JVM test task had no source. The API 35 emulator passed both instrumentation tests for tab switching and the empty Room database.
- The merged manifest has no INTERNET permission. AGP warns that its tested compile SDK range ends at API 36.1. A physical device test is still pending.
- Next is Phase 1, the pure-Kotlin parsers and fixture-driven JVM tests. The kit's nine synthetic fixtures are in place.

## 2026-12-07 — Phase 1: Add SMS domain parsers

- Implemented Android-independent sender, category, OTP, money, transaction, bill, and travel parsing. Fixture expectations remain unchanged.
- All 9 fixture cases and 6 parser edge tests passed. Debug APK, unit tests, and lint succeeded.
- Next is Phase 2, indexing Android SMS and displaying the inbox.

## 2026-12-07 — Phase 2: Build the read-only SMS inbox

- Added SMS and contacts permissions, Room migration, batched provider indexing and reconciliation, searchable conversations, category filters, and unread indicators.
- Debug build, all 15 JVM tests and lint passed. Physical-device import verification is pending.

## 2026-12-07 — Phase 3: Handle the default SMS role

- Confirmed a synthetic emulator SMS reached the Phase 2 read-only inbox.
- Added Android SMS role onboarding, inbound provider writes, multipart send and delivery tracking, per-category notifications, OTP copy, compose intents, and confirmed deletion.
- Debug build, 15 JVM tests, and lint passed. Carrier delivery, dual-SIM routing, and OTP notification Copy still need real-phone verification.

## 2026-12-07 — Phase 4: Organize conversations and senders

- Confirmed the Phase 3 APK opens SMS links and receives a synthetic SMS while holding the default role on the API 35 emulator.
- Added persistent stars, sender category overrides, blocking and unblocking, conversation actions, and a background re-sort that preserves overrides.
- Debug build, 15 JVM tests, and lint passed.

## 2026-12-07 — Phase 5: Add the finance tab

- Indexed parsed debits, credits, account suffixes, and reported balances in Room. Finance shows monthly totals, account history, and the date attached to each reported balance.
- Debug build, 15 JVM tests, and lint passed. The user’s anonymized bank SMS are still needed to verify their formats.

## 2026-12-07 — Phase 6: Schedule SMS and custom reminders

- Added dated bill, train, and flight reminders, custom reminders, source SMS links, and Done, Snooze, and Delete actions.
- WorkManager schedules future reminders by unique reminder ID. Debug build, all 15 JVM tests, and lint passed. A two-minute emulator notification check is in progress.

## 2026-12-07 — Phase 7: Export and restore local backups

- Verified the two-minute reminder notification. An emulator SMS moved into Transactions populated the expected finance balance and spend.
- Added versioned JSON export and restore with Android’s system file picker. Restore deduplicates by address, date, and body, remaps reminder sources, and restores stars and sender rules.
- Debug build, 16 JVM tests, and lint passed. The app requires the default SMS role for restore.

## 2026-12-07 — Phase 8: Finish settings, privacy, and performance checks

- Added system, light, and dark themes, notification controls, Finance authentication, and opt-in OTP and promotion retention with a confirmation dialog. Added Android backup exclusions and restricted the manual file picker to local storage.
- Reduced SMS reconciliation to lightweight provider and Room metadata. An API 35 emulator test indexed 20,000 synthetic messages, checked inbox paging, and verified that blocking hides both starred rows and conversations.
- The final APK passed assembly, all 16 JVM tests, and all 3 emulator instrumentation tests. Lint reported 0 errors, 20 warnings, and 1 hint. The final merged manifest has no INTERNET permission.
- On the disposable emulator, verified default-role SMS receipt, SMS compose links, sender category overrides, Finance balance and spend, a two-minute reminder, and JSON export/restore without duplicate SMS. After clearing app data, restoring the JSON also recovered the saved reminder.
- Physical-phone checks remain for carrier send and delivery status, dual-SIM selection, OTP notification Copy, Finance authentication, scrolling, and the user's bank SMS formats.
