# Differences from the iOS app

The Android app follows the features, screens and file formats of
[Kitbag for iOS](https://github.com/tinylevers/Kitbag) `v0.8.5`. This page lists where it differs on purpose.

## Required by Android

- **Installation.** The app is installed from an APK. It has no store listing.
- **Backup.** Android's cloud backup is off. Move data with a `.kitbag` backup. The daily backup is written to a folder
  chosen with the system's folder picker.
- **Permissions.** Android asks for permission to post notifications. Reminders use exact alarms and are set again after
  the device restarts. The app has no location permission, like the iOS app.
- **Privacy text.** [`PRIVACY.md`](../PRIVACY.md) describes the Android app.
- **App icon.** A chosen icon takes effect when you leave the app, because Android replaces the launcher entry.
- **Notification actions.** Android shows three actions: Mark as done, Snooze 1 hour and Remind me tomorrow. The iOS
  "Snooze 10 minutes" action is left out.
- **Signing expiry.** The iOS notice and reminder about an expiring signature have no Android counterpart.
- **Widgets.** Timetable and Deadlines are Home Screen widgets. There are no Lock Screen widgets.
- **Your other apps.** Tapping Routeline or Mantissa opens the app when it is installed, and otherwise the releases page
  of its Android version, where the iOS app opens the App Store.
- **Navigation.** The system Back gesture closes editors and goes back a screen. Screen titles are at the left of the top
  bar, with their menus at the right.

## Where an exact copy was not worth it

- Classes that overlap are drawn side by side on the timetable page. The iOS app draws one over the other.
- The notes search field is at the top of the list.
- Class times follow the device's 12-hour or 24-hour setting. The hour labels of the printed page use the 12-hour clock,
  as on iOS.
- Some of the longer explanations under settings are shorter or left out.
- Backups have their own screen under Settings.
- The deadline widget shows the date with the time. The iOS widget shows the weekday and the time.

## iOS changes after the baseline

These came after `v0.8.5` and have not been ported:

- `0.8.6` to `0.8.7`: the organisation name, and the support page as the contact.
- `0.8.8`: larger small text and 44-point tap targets, including in widgets.
