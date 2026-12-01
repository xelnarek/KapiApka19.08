# Android Google sign-in and Firebase configuration repair

## Proven root causes

1. The repository previously had no `app/google-services.json`. The Google Services Gradle plugin was configured to WARN and continue, while `FirebaseAppBootstrap` manually created the Android Firebase default app using a Web app ID and an older Web API key.
2. The latest AI Studio export contains a real Firebase Android client for package `com.aistudio.kapikluska.rt6q`, Android App ID `1:891749844649:android:aa62d267140b79dba68bb8`, Android OAuth client, and Web OAuth client. This file is now committed at `app/google-services.json`.
3. The previously distributed CI debug APK was signed with SHA-1 `F887DED2C691AC46A16A6ED7639F0D1F6059F887`; the Android OAuth client in the exported Firebase config currently lists `FB687A1E986E3D8E4FC7084C09E14E923998E433`. These fingerprints do not match. The CI runner creates a new debug keystore, so its debug signature is not stable and must not be used as an OAuth-ready distribution APK.

## Code changes

- The Android Firebase bootstrap now initializes only from the Google Services-generated Android resources.
- Google Credential Manager now reads the generated `default_web_client_id`, so the OAuth Web client ID and Firebase project config come from the same `google-services.json`.
- The Google Services Gradle plugin now fails the build if the Android Firebase config is missing.
- CI continues to run Android unit tests and debug compilation, but no longer uploads the ephemeral debug APK.
- CI creates and publishes a release APK only when a stable keystore is configured and its actual SHA-1 matches the Android OAuth fingerprint in `google-services.json`.

## Required signing setup

The Firebase Android OAuth client currently trusts SHA-1:

```
FB:68:7A:1E:98:6E:3D:8E:4F:C7:08:4C:09:E1:4E:92:39:98:E4:33
```

The existing release key must have this fingerprint to work without changing Firebase Console. The Android Gradle release signing config expects alias `upload`.

Add these GitHub Actions repository secrets only (never commit them):
- `ANDROID_KEYSTORE_BASE64`: base64-encoded existing `my-upload-key.jks` / upload keystore
- `STORE_PASSWORD`: keystore password
- `KEY_PASSWORD`: key password for alias `upload`

If the existing private key is unavailable or has a different SHA-1, create/use a stable signing key, add its SHA-1 to the Android app in Firebase Project Settings and the Android OAuth client in Google Cloud Console, then download a fresh `google-services.json`. The private key must be retained for every future update of the app.

## Firebase Console checks still required

- Authentication → Sign-in method: Google provider enabled.
- App Check: if enforcement is enabled for Authentication, Firestore, or Storage, register the debug token printed by `DebugAppCheckProvider` in Logcat for the test device. Do not place that token in source control.
- The app must be tested on a physical Android device after installing an APK whose signing SHA-1 passed the CI check.

## Acceptance criteria

1. Google Credential Manager shows the account picker and completes FirebaseAuth sign-in.
2. FirebaseAuth returns a non-anonymous user and a non-empty UID.
3. Firestore reads/writes work on the Android named database `ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8`.
4. Two Android devices signed into the same Firebase project observe the same PACZKI, T1/MRN and GATE changes without restart.
5. The release APK signer SHA-1 exactly matches an Android OAuth certificate in `app/google-services.json`.

A successful Gradle build or emulator rules test alone does not prove Google OAuth or two-device realtime sync. Do not mark the app production-verified until the device acceptance criteria pass.
