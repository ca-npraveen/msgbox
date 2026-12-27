# Parity audit: MsgBox vs Microsoft SMS Organizer

Audited 27 Dec 2026. Microsoft's app shows an in-app notice that it retires on **17 January 2027**
(reported by [Android Authority](https://androidauthority.com/microsoft-sms-organizer-app-shutdown-date-3743548)).

**Sources for Microsoft's features:** [Android Central review](https://www.androidcentral.com/microsoft-sms-organizer-perfect-messaging-app),
[Microsoft "Smart5"](https://news.microsoft.com/en-in/?p=67179),
[Microsoft Offers launch](https://news.microsoft.com/en-in/features/sms-organizer-offers-feature-launch/),
[Digital Inspiration review](https://labnol.org/software/best-sms-texting-android-app/30053).
These date from 2017 to 2019 and the Play listing could not be read, so a feature added later may be missing here.

"Before" is the app as it was on 7 Dec 2026. "Now" is this version.

> **Status: built, and tested on an Android 15 emulator.** Real carrier sending, two SIMs, MMS notices, your own banks' SMS
> formats and automatic backup over several days still need a real phone. See [the phone checklist](TESTING.md).

| Microsoft SMS Organizer | Before | Now |
|---|---|---|
| Personal / Transactions / Promotions / Starred tabs | Buried in 9 tiles and a dashboard | Yes, the same four tabs |
| Sorting done on the phone | Yes | Yes |
| Choose which tab opens first | No | Yes |
| Rule: always put this sender in a chosen tab | Yes | Yes |
| Blocked messages kept in their own folder | Hidden, could not be read | Yes |
| Configurable swipes (mark read, move) | No | Yes, same defaults |
| OTP: copy from the notification | Yes | Yes |
| OTP: copy and delete in one tap | No | Yes |
| Auto-delete old OTPs | Yes | Yes |
| Auto-delete promotions | Yes | Yes |
| Auto-delete blocked messages | No | Yes |
| Promotions silent by default | Yes | Yes |
| Reminders: bills, trains, flights | Yes, limited date formats | Yes, more formats |
| Reminders: movies, bus, bookings and appointments | No | Yes |
| Custom reminder on any SMS | Yes | Yes |
| Finance: accounts, balances, monthly spend | Missed several common bank formats | Yes, wider coverage |
| Lock Finance | Yes | Yes |
| Offers found in your own SMS | No | Yes |
| Schedule an SMS | No | Yes |
| Signature | No | Yes |
| Dark theme | Yes | Yes |
| Automatic backup | Manual only | Yes, to a folder on the phone |
| Restore | Yes | Yes |
| **Deliberately different** | | |
| Backup to Google Drive | No | No. Nothing leaves the phone |
| Web coupons from Bing | No | No. Needs the internet |
| Free SMS over the internet | No | No. Needs a server |
| Offer pop-ups when you open a shopping app | No | No. Needs usage tracking |
| **Remaining gap** | | |
| Picture messages (MMS) | Notice only | Notice only. See below |

## Everyday features a default SMS app needs

| Feature | Before | Now |
|---|---|---|
| Reply and Mark read from the notification | No | Yes |
| One notification per sender | No, one per SMS | Yes |
| Notification clears when the chat is opened | No | Yes |
| Pick a contact when writing a message | No, number only | Yes |
| Send to several people (separate SMS each) | First number only | Yes |
| Retry a failed SMS | No | Yes |
| Dual SIM | Had to choose every time | Remembers the SIM |
| Select several chats at once | No | Yes |
| Search every tab together | Current filter only | Yes |
| Tap links and numbers in a message | No | Yes |

## Remaining gap: MMS

MsgBox does not download or send picture messages. When one arrives it shows a notice instead of dropping it silently.
MMS needs a live carrier connection to build and test, so it is not claimed here.

## Design rules

1. No `INTERNET` permission, so the app cannot send data over the network. SMS goes only through the phone's own SMS service.
2. Three places only: **Messages, Reminders, Finance**. Everything else sits in one menu.
3. SMS access is used only while MsgBox is the default SMS app, as Google Play requires.
4. Deleting is always confirmed, and auto-delete is off until switched on. Starred messages are never auto-deleted.
