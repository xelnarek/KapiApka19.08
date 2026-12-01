# Firebase and realtime sync configuration — kf5f

- Android package: `com.aistudio.kapikluska.kf5f`
- Firebase project: `kapi-kluska`
- Firestore database: `(default)`
- Google sign-in uses the OAuth Web Client ID generated from `google-services.json`.
- Firestore SDK offline persistence is enabled with a 100 MiB local cache.
- GATE keeps a local SQLite database and outbox for offline writes.

Before deployment, enable Google Authentication in Firebase Console and deploy Firestore/Storage rules to project `kapi-kluska`. The published APK must use SHA-1 `FB687A1E986E3D8E4FC7084C09E14E923998E433`.
