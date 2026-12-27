# Publishing MsgBox on Google Play

Rules checked on 27 December 2026. Google changes them, so follow the Play Console where it differs.

## Before you start

1. A Google Play developer account. Google charges a one-time fee and checks your identity.
2. **If it is a personal account created after 13 November 2023**, Google requires a closed test first: at least 12 testers,
   opted in for 14 days in a row. Then you apply for production access.
3. The privacy policy at a public web address. `PRIVACY.md` in the public GitHub repository works.

## 1. Create your upload key

Do this once, and choose your own passwords. Keep the file and the passwords in a safe place outside this folder.

```powershell
keytool -genkeypair -v -keystore D:\keys\msgbox-upload.jks -alias msgbox -keyalg RSA -keysize 4096 -validity 10000
```

`keytool` comes with the JDK. The folder `D:\keys` must already exist.

Then create `keystore.properties` in the project folder. Git ignores it.

```
storeFile=D:/keys/msgbox-upload.jks
storePassword=your password
keyAlias=msgbox
keyPassword=your password
```

## 2. Build the file to upload

```powershell
.\gradlew.bat bundleRelease
```

Upload `app/build/outputs/bundle/release/app-release.aab`. Accept Play App Signing when asked. Increase `versionCode` in
`app/build.gradle.kts` for every upload.

The Play version is signed with a different key from the test APK. Android will not update one to the other: make a backup in
MsgBox, uninstall the test version, then install from Play and restore.

## 3. Store listing

**App name:** MsgBox: SMS Organizer

**Short description:** Sorts your SMS on your phone. No ads, no internet, open source.

**Full description:**

> MsgBox is a simple SMS app that keeps your inbox tidy.
>
> Messages from people, services and shops go into separate tabs. Copy one-time codes from the notification. Get reminders
> for bills, trips and bookings found in your SMS. See balances and spending from your bank's SMS alerts.
>
> Everything stays on your phone. MsgBox has no internet access, no ads, no accounts and no tracking.
>
> • Personal, Transactions, Promotions and Starred tabs
> • Copy a code, or copy it and delete the message
> • Schedule SMS and send to several people
> • Block senders
> • Optional automatic clean-up of old codes and promotions
> • Backup and restore on your phone
> • Dual SIM, dark theme, fingerprint lock for Finance
>
> MsgBox must be your default SMS app. It handles text messages only, not picture messages (MMS). Bank, bill and offer
> detection is made for SMS formats common in India.
>
> Free software under the GNU GPL v3.

Do not use Microsoft's name or logo in the listing. You also need a 512 × 512 icon, a 1024 × 500 feature graphic and at
least two phone screenshots. Use made-up messages in the screenshots.

## 4. App content answers

| Form | Answer |
|---|---|
| Privacy policy | The web address of `PRIVACY.md` |
| Ads | No |
| App access | All features work without a login. MsgBox must be set as the default SMS app |
| Data safety: does the app collect or share data? | No. Processing on the phone is not collection |
| Target audience | 18 and over is the simplest choice |
| Financial features | None. MsgBox only summarises SMS already on the phone |
| Category | Communication |

**SMS and Call Log permissions declaration**

- Core use: **Default SMS handler**
- Permissions: `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`
- Explanation: "MsgBox is an SMS app. It asks to be the default SMS handler before asking for any SMS permission, and stops
  using SMS when it is no longer the default. SMS are processed only on the device. The app has no internet permission."
- Google may ask for a short video. Show the first screen, the default SMS prompt, a message arriving, and a reply.

**Contacts.** `READ_CONTACTS` shows who sent each message and suggests recipients. From 27 January 2027 Google limits broad contacts
access to apps that need it for a core feature, so expect a declaration for this too. If Google refuses, MsgBox still
works without it and shows numbers instead of names.

**Exact alarms.** MsgBox uses `SCHEDULE_EXACT_ALARM`, which the user can turn on in Android settings. It does not use
`USE_EXACT_ALARM`, which Google limits to alarm and calendar apps.

## 5. Before you press publish

- Complete [the phone checklist](TESTING.md) on your own phone.
- Roll out to a small share of users first.
