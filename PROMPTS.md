# PROMPTS.md — How to drive Codex to build Inbox Sorter

## A. One-time setup (do this yourself, ~15 minutes)

Codex hallucinates most when it **can't run the build**. So give it a real project and a
working Gradle.

1. Install **Android Studio** (it brings the JDK and Android SDK).
2. Android Studio → **New Project → Empty Activity** (the Compose one).
   - Name: `Inbox Sorter`, package e.g. `com.yourname.inboxsorter`
   - Minimum SDK: **API 29 (Android 10)**
   - Build language: Kotlin DSL
   - Click Run once to confirm the empty app builds and opens on your phone/emulator.
3. In the project root, open a terminal and run `git init && git add . && git commit -m "template"`.
4. Copy these files into the **project root**: `AGENTS.md`, `SPEC.md`, and create an empty
   `PROGRESS.md`.
5. Copy `fixtures/sms_cases.txt` to `app/src/test/resources/fixtures/sms_cases.txt`
   and `sender_map.json` to `app/src/main/assets/sender_map.json`.
6. **Add your own real SMS** to the fixtures file: 30–50 messages from your phone (bank
   debits/credits, card bills, OTPs, PNRs, promotions, personal). Replace names, account
   digits and phone numbers with fake ones, but keep the wording exactly. This is the single
   best defence against hallucinated parsing.
7. Run **Codex CLI locally inside the project folder** (not a cloud sandbox), so `./gradlew`
   works. Codex reads `AGENTS.md` automatically.
8. **Before** switching your phone's default SMS app: in SMS Organizer use its backup option
   one last time. Your SMS themselves live in Android's shared SMS store, so the new app will
   see them, but stars/reminders inside SMS Organizer will not carry over.

## B. Golden rules while using Codex

- One phase per Codex session. Paste the phase prompt, let it finish, read the report.
- After each phase: run the app yourself, then `git commit`. If a phase goes wrong:
  `git reset --hard` and re-run the prompt — don't let it pile fixes on a broken base.
- If Codex says "BUILD SUCCESSFUL" but didn't show the output, reply:
  *"Run `./gradlew assembleDebug testDebugUnitTest lintDebug` and paste the last 30 lines."*
- If it adds a library not in SPEC.md §3 or changes versions, reply:
  *"Revert that. AGENTS.md rule 2/3. Use only allowed libraries and existing versions."*
- When a real SMS is parsed wrongly: add it to the fixtures file with the correct
  `expect.*` lines, then use the **Fix-a-parser prompt** (section D).

---

## C. The prompts

### C0 — Master kickoff (paste first, in every new session)

```
You are a senior Android engineer working in this repository.

Before doing anything:
1. Read AGENTS.md, SPEC.md and PROGRESS.md completely.
2. Inspect the existing project: settings.gradle.kts, build.gradle.kts (root and app),
   gradle/libs.versions.toml, AndroidManifest.xml, and the existing source files.
3. Reply with:
   a) the exact AGP, Kotlin, Compose BOM, compileSdk, minSdk, targetSdk versions you found
      in the files (quote them; do not guess),
   b) which phase from SPEC.md §9 is next according to PROGRESS.md,
   c) a numbered plan of the files you will create/modify for that phase,
   d) anything in the spec that is ambiguous or that you are UNSURE about.

Do NOT write code yet. Wait for me to reply "go".
```

### C1 — Phase runner (paste after you approve the plan)

```
go. Implement Phase <N> — <phase name> from SPEC.md §9, and nothing else.

Rules:
- Follow AGENTS.md exactly (no invented APIs, no version changes, allowed libraries only,
  no fake data in production code, pure-Kotlin domain layer).
- Work in small steps. After each step run:
  ./gradlew assembleDebug testDebugUnitTest lintDebug
  and fix real errors before moving on.
- If you need a library version you're not 100% sure of (especially KSP), STOP and ask me.
- If an Android API's behaviour is uncertain, mark it UNSURE / TODO(verify) — don't guess.
- When the phase's "Done when…" condition from SPEC.md §9 is met, stop.

Finish with the report block from AGENTS.md §2 and append to PROGRESS.md.
```

### C2 — Phase-specific extras (add under C1 for that phase)

**Phase 0 – Setup**
```
Extra for Phase 0:
- Add Room with KSP. First tell me the Kotlin version in the project and the KSP version you
  intend to use, and wait for my confirmation before editing Gradle files.
- Create the package folders from AGENTS.md §5 with minimal placeholder files only where
  needed to compile (no fake data).
- Theme: dark and light colour schemes; dark background close to #000000, accent close to
  #7B8CDE (periwinkle), chips with rounded pill shape like SPEC.md §2.
```

**Phase 1 – Domain + tests**
```
Extra for Phase 1:
- Write the fixture loader first: one parameterised JUnit test that reads every
  "### case:" block in app/src/test/resources/fixtures/*.txt and checks every expect.* line.
- Then implement each parser until all cases pass. Do not edit the fixture file to make
  tests pass. If you think a fixture expectation is wrong, list it and ask me.
- Show me the final test summary (tests run / failures).
```

**Phase 2 – Read-only inbox**
```
Extra for Phase 2:
- Query Telephony.Sms.CONTENT_URI with an explicit projection
  (_id, thread_id, address, body, date, date_sent, type, read, sub_id) — sub_id may be
  missing on some devices, so read it with getColumnIndex and handle -1.
- Import in batches of 500 on Dispatchers.IO with a progress UI.
- Contact names via ContactsContract.PhoneLookup, cached in memory.
- Conversation list rows must match SPEC.md §2 (avatar rules, bold unread, date format,
  unread badge, red dot on chips).
```

**Phase 3 – Default SMS app**
```
Extra for Phase 3:
- Copy the four manifest components from SPEC.md §4 exactly.
- Explain, before coding, the full flow for: (1) an incoming SMS while we are default,
  (2) sending a multipart SMS with status updates, (3) what happens when we are NOT default.
  Wait for my "go".
- Notification channels: personal, transactions, otp, promotions (promotions = silent,
  off by default in our settings), reminders.
- I will test on a real phone; list exact manual test steps in the report.
```

**Phase 5 – Finance**
```
Extra for Phase 5:
- Use the parsers from Phase 1 only — no new regex in the UI or repository layer.
- Show "as of <date>" next to every balance. Never compute a balance by adding up
  transactions; only show balances that appeared in an SMS.
```

**Phase 6 – Reminders**
```
Extra for Phase 6:
- WorkManager unique work per reminder ("reminder-<id>", REPLACE). Cancel work when a
  reminder is deleted or marked done. Add a debug-only button "fire test reminder in 2 min".
```

**Phase 7 – Backup**
```
Extra for Phase 7:
- Use kotlinx.serialization with a versioned schema ("schemaVersion": 1).
- Restore must never create duplicates; write a unit test for the dedupe logic.
```

### D — Fix-a-parser prompt (use whenever a real SMS is mis-sorted)

```
I added new cases to app/src/test/resources/fixtures/sms_cases.txt (the last <K> cases).
1. Run the fixture test and show me which cases fail and the actual vs expected values.
2. Fix the parser RULES so these pass without breaking any existing case.
   Do not special-case a single sender or message text.
3. Bump the parserVersion constant so existing messages get re-parsed.
4. Run ./gradlew testDebugUnitTest and paste the summary. Report as per AGENTS.md §2.
```

### E — Debug prompt (when something crashes on the phone)

```
The app crashed / misbehaved. Here is what I did: <steps>.
Here is the logcat output: <paste from Android Studio Logcat, filtered by the package>.

Do not change code yet. First:
1. Identify the exact file and line from the stack trace.
2. Explain the root cause in 3–5 sentences, quoting the relevant code.
3. Propose the smallest fix. Wait for my "go".
```

### F — Review prompt (run at the end of each phase, in a fresh session)

```
Read AGENTS.md and SPEC.md. Review the diff of the last commit (git show HEAD) as a strict
reviewer. Check: invented or non-existent APIs, unclosed cursors, main-thread provider/DB
access, money stored as Double, message bodies/OTPs in logs, INTERNET permission,
unhandled null columns, missing tests for parser rules, fake data in production code,
anything that violates SPEC.md. List problems with file:line. Do not fix anything yet.
```
