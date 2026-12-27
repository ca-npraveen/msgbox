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

## 2026-12-07 — Phase 9 partially complete

- The fixture check found nine cases. Implemented the allowed fixes in 9.1–9.3 and 9.6–9.7. The new Personal OTP regression brings the total to ten. Sections 9.4 and 9.5 await at least 20 anonymized real SMS examples.
- Room migration 6 to 7 dismisses automatic reminders more than 24 hours overdue and preserves custom reminders. The importer and backup restore also apply the age limit. The composer, SMS links, and quick replies normalize formatted numbers.
- Incoming MMS produces a generic notice. Incoming SMS retries a failed insert once, indexes the inserted row directly, and uses a private high-priority fallback notification if the message cannot be stored or indexed. OTP extraction is independent of the sender category.
- The debug build, 24 JVM tests, lint with zero errors, and four API 35 emulator tests passed. Emulator smoke checks confirmed a personal sender's OTP SMS appeared in Personal and still generated an OTP notification. An encoded link displayed the normalized first recipient and a multiple-recipient warning.
- Verify carrier MMS and formatted-number SMS sends on a phone. The failure-notification retry branches were tested at the unit level. Phase 9 remains open for the fixture-backed parser work and the user's test-and-commit checkpoint.

## 2026-12-07 — Emulator crash fixes and msgbox rename

- Reproduced the backup picker crash on Android 15. Biometric pulled in Fragment 1.2.5, which rejected Activity Result request codes. Constrained the existing transitive dependency to Fragment 1.5.4 and added an activity-result launch regression test.
- Reproduced an opening crash by damaging the disposable emulator's DataStore file. SMS synchronization now uses an in-memory checkpoint if preferences cannot be read or written. Rechecked startup, SMS receipt, Finance locking, and byte-for-byte preservation of the damaged file.
- Renamed the Android app and its backup filename prefix to msgbox. The Android package remains `com.inboxsorter.app`. Verified installation in place, preservation of a starred conversation and reminder across a Room 6-to-7 upgrade, and the renamed app in Android's default SMS chooser.
- Emulator feature checks covered incoming SMS, OTP Copy, multipart send with Delivered status, inbox filters and search, stars, read status, blocking and unblocking, confirmed deletion, Finance totals and PIN unlock, bill and timed reminders, retention confirmation, and file-picker export and duplicate-safe restore.
- The signed debug APK passed assembly, 24 JVM tests, 5 emulator tests, and lint with 0 errors. The user's phone startup, physical dual SIM, and carrier MMS delivery still need device verification.

## 2026-12-07 — MsgBox visual redesign

- Updated the launcher icon, welcome screen, Home, Inbox, conversation, and Settings and Automation from the supplied images. Home category counts and Inbox unread badges come from indexed SMS. Work shows non-OTP service messages without a parsed banking transaction. Banking shows messages with parsed transactions.
- Linked the redesigned screens to existing SMS, notification, Finance, reminder, blocked-sender, and backup actions. Verified first-run onboarding, populated Home and Inbox, SMS delivery from a conversation, and both Settings tabs on Android 15.
- The signed debug APK passed assembly, 24 JVM tests, and lint with 0 errors. All five Android 15 instrumentation tests passed during redesign verification. Physical-phone startup still needs a check.

## 2026-12-27 — MsgBox 1.0.0: simpler UI, SMS Organizer parity, open source

- Compared the app with Microsoft SMS Organizer in `docs/PARITY_AUDIT.md` and closed the gaps except MMS. This replaces the 7 December dashboard design.
- Screens: three tabs (Messages, Reminders, Finance) and one menu. The app stays on the welcome screen until it is the default SMS app.
- Added scheduled SMS, several recipients, contact suggestions, retry, multi-select, configurable swipes, a readable Blocked list, offers, signature, automatic local backup, and Reply / Mark as read / Copy and delete in notifications. Reminders now cover buses, movies and bookings.
- Room 7 to 8 adds `scheduled_sms`. Updating over the 7 December APK kept its messages.
- Pressed every button on an Android 15 emulator, on the shrunk release build. This found and fixed: deleting or blocking a chat from the list did nothing; a swiped row stayed hidden; a new contact's name did not appear until restart; and the first automatic backup waited a day.
- Results: `assembleDebug testDebugUnitTest lintDebug assembleRelease bundleRelease` BUILD SUCCESSFUL, 50 unit tests, lint 0 errors and 24 warnings. 6 on-device tests pass.
- Release build uses R8 and is 4.8 MB. It has no INTERNET permission.
- Added GPL-3.0 licence, README, privacy policy, Play Store guide and phone checklist.
- Left: MMS, real-phone checks in `docs/TESTING.md`, and parser cases from real anonymised SMS. The new parser cases are invented.
