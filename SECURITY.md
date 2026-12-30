# AKSARA Security Policy

## Access & Data Protection
- Only the two authorized accounts (Admin and User) are permitted to access planners, chat messages, and active sessions.
- Backups and system controls are restricted to the Admin account.
- Device login limits allow at most 2 active sessions per account (1 Google Sign-In slot + 1 Security Key slot).
- Hardened Firebase Realtime Database rules are stored in `database.rules.json`. Apply them in **Firebase Console → Realtime Database → Rules** to resolve insecure-rule email alerts.

## Note on Security Key Sign-In
When enforcing `auth != null` rules in Firebase Realtime Database, Google Sign-In sessions automatically attach a Firebase ID token. Security Key sessions require Firebase Auth sign-in on the device as well before strict `auth != null` rules are enabled on the live database.

## Reporting a Vulnerability
Report any security concern directly to the repository owner via a private message or GitHub Security Advisory.
