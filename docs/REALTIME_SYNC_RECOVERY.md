# Realtime sync recovery — AI Studio export review

## Implemented in this change set

- PACZKI Firestore listeners now reattach after listener failures with exponential backoff; they keep the last emitted state instead of emitting an empty collection on every error.
- T1/MRN observes even before Google sign-in is restored, waits for an authenticated session, and retries the snapshot listener after errors. Its local operation queue remains intact until Firestore confirms writes.
- GATE listeners are isolated per collection. A failure in one collection no longer terminates the other seven. The status is marked LIVE only after all eight collections have delivered server-confirmed snapshots.
- GATE retries its pending outbox and photo uploads independently every 20 seconds while signed in.
- Standalone Web panel disposes old listeners before reconnecting, uses 2/5/10/30-second retry intervals, and displays its Firebase connection as a separate database rather than claiming Android LIVE.
- Firestore rules have been aligned to the stricter AI Studio export: unauthenticated/anonymous access is blocked for PACZKI, T1/MRN, audit and GATE; writes are schema-validated; legacy collections are locked.
- Root `.firebaserc` pins the Android Firebase project. `app/firebase.json` is hosting-only so running Firebase CLI from `app/` cannot accidentally deploy rules to the legacy default database.

## Database topology — not yet unified

Android config points to project `round-tracker-6q6d2` and named Firestore database `ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8`.

The standalone browser panel still points to project `kapi-kluszka` and the default database `(default)`. This is a separate data store. Its reconnect logic improves availability only for that legacy browser database; it does not make it the same store as Android.

Do not switch the browser to the named database using the current JavaScript SDK preview API for production. A deliberate migration or authenticated backend/API bridge is required before claiming Android ↔ Web cross-sync.

## Firestore rules deployment gate

The stricter rules are committed for review but must not be deployed to production until the emulator tests and a data backup are completed. The deployment target in the root `firebase.json` is the Android named database.

From repository root, after logging into the correct Firebase account:

```bash
firebase use round-tracker-6q6d2
firebase deploy --only firestore
```

The web hosting config is separate and does not deploy Firestore rules.

## Acceptance checks

Use two independently signed-in Android devices on the same Google/Firebase project:

1. Wait until each device reports LIVE (server-confirmed, not cache-only).
2. Add a PACZKI record on device A; verify it appears on B without app restart.
3. Change status and sector on A; verify the exact update on B.
4. Delete a record and verify B removes it after the server confirmation.
5. In T1/MRN, add a multi-package document, change status, and verify all records on B.
6. In GATE, create/update a delivery, unit, dispatch and driver; verify changes on B.
7. Turn off network on A, make a local change, restore network and verify the pending queue drains once without duplicates or overwriting newer edits.
8. Sign out and sign in again; confirm listeners reattach without restarting the app.

No two-device runtime acceptance test has been performed by this change set. Do not mark the deployment as production-verified until it passes.


## Automated realtime listener smoke test

CI includes an emulator test in which one authenticated PACZKI client creates and updates a package while a second authenticated client is already subscribed with `onSnapshot`. The test must receive the remote update within 8 seconds and verifies the final status, sector and AWB. It does not use a polling query.

This is a backend/rules/SDK integration check. It confirms that two authorized clients can receive a Firestore realtime update in the emulator; it does **not** prove that the Android application is currently connected on a physical device. Physical acceptance still requires two Android devices signed in to the same Firebase project and named database.

## Android listener cadence and behavior

- PACZKI: one long-lived Firestore snapshot stream; it reattaches after listener failure with retry delays of 2, 5, 10 and 30 seconds. Incoming data is event-driven, not polled every few seconds.
- T1/MRN: one long-lived snapshot listener; it waits for restored Google auth in 5-second intervals and retries after listener errors with 2/5/10/30-second backoff. Its local outbox is retried every 10 seconds.
- GATE: eight independent snapshot streams; a failed stream reconnects with 2/5/10/30-second backoff without cancelling its siblings. The local outbox/photo recovery loop runs every 20 seconds.

The retry intervals are recovery mechanisms, not the normal incoming-data refresh interval. Firestore sends snapshot events when data changes and manages the underlying connection automatically.


## AI Studio → GitHub CI policy

GitHub Actions runs the Android build/config validation and Firestore emulator tests on pushes to any branch, so an AI Studio branch push is checked even before it is merged to `main`. Signed release APK publication remains restricted to a push or manual workflow run on `main`, and only proceeds when the configured stable keystore matches the Firebase Android OAuth certificate.
