# Offline Bulk SMS (Kotlin / Android)

A local-only Android starter project. It does not request Internet permission and sends through the selected active SIM using Android `SmsManager`.

## Import format

CSV or first worksheet of XLSX, with a header row and these columns in order:

| name | phone | consent |
|---|---|---|
| Rahim | 01712345678 | yes |
| Karim | +8801812345678 | no |

Only valid Bangladeshi mobile numbers with an explicit `yes`, `হ্যাঁ`, `1`, or `true` consent value are eligible. The user must also confirm consent in the app before starting.

CSV should be UTF-8. For XLSX, phone cells are best stored as Text to preserve leading zeroes.

## Build

Open in Android Studio (JDK 17), or run:

```bash
./gradlew assembleDebug
```

The GitHub Actions workflow builds the debug APK on push or manual run.

## Important Android limitations

- SMS requires an active SIM, carrier coverage, SMS balance, and runtime `SEND_SMS` permission.
- Some devices/carriers do not expose multiple SIM subscriptions consistently.
- Android may stop work after Force Stop, reboot, battery restrictions, or manufacturer background limits.
- Sent-result callbacks can be delayed; this starter counts send-result callbacks, not delivery receipts.
- Do not use for unsolicited, deceptive, or unlawful messaging. Follow local law and carrier rules.
- This is a starter implementation; test with a small consented test list before real use.
