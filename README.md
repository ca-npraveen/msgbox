# MsgBox

A simple SMS app for Android that sorts your messages into tabs. Everything happens on your phone.

- **No internet access.** The app does not request the internet permission, so it cannot send your messages anywhere.
- **No ads, accounts or tracking.**
- **Free and open source** under the [GNU GPL v3](LICENSE).

## What it does

- Sorts SMS into **Personal**, **Transactions** and **Promotions**, plus a **Starred** tab
- Copies one-time codes from the notification, and can delete the message at the same time
- Finds bills, trips and bookings in your SMS and reminds you
- Shows bank balances and monthly spending from your bank's SMS alerts, with an optional lock
- Lists offers and codes found in your own promotional SMS
- Schedules SMS, sends to several people, and works with two SIMs
- Blocks senders and keeps their messages in a separate list
- Deletes old codes, promotions and blocked messages, if you turn it on
- Backs up and restores to a file or folder on your phone

Bank, offer and reminder detection is written for the SMS formats common in India. Other formats may not be recognised.

**Not supported:** picture messages (MMS). MsgBox tells you when one arrives, but cannot open it.

See [the comparison with Microsoft SMS Organizer](docs/PARITY_AUDIT.md). MsgBox is an independent project and is not
connected with Microsoft.

## Requirements

Android 10 or newer. MsgBox must be your default SMS app, because Android and Google Play only allow default SMS apps to
read and send SMS this way. You can switch back in Android settings at any time.

## Build it

You need JDK 17 and the Android SDK (platform 37).

```
./gradlew assembleDebug testDebugUnitTest lintDebug
```

The app is written to `app/build/outputs/apk/debug/`. Release signing is described in [docs/PLAY_STORE.md](docs/PLAY_STORE.md).

## Contribute

Reports about SMS that are sorted or read wrongly are the most useful. **Change every name, number, amount, code and link
before posting an SMS.** New parsing rules need an example in `app/src/test/resources/fixtures/`.

## Privacy

See the [privacy policy](PRIVACY.md).
