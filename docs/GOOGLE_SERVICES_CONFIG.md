# Firebase Android configuration for GitHub Actions

The repository intentionally does not track `app/google-services.json`. The Android Gradle Google Services plugin and the CI Firebase/OAuth validator still require that file during a build.

## Configure the repository secret

1. Download the Android `google-services.json` for Firebase project `kapi-kluska` and package `com.aistudio.kapikluska.kf5f`.
2. In GitHub, open **Settings → Secrets and variables → Actions → New repository secret**.
3. Create a secret named `GOOGLE_SERVICES_JSON_BASE64`.
4. Set its value to the Base64 encoding of the complete JSON file.

Linux with GitHub CLI:

```bash
base64 -w0 app/google-services.json | gh secret set GOOGLE_SERVICES_JSON_BASE64 --repo xelnarek/KapiApka19.08
```

macOS:

```bash
base64 app/google-services.json | tr -d '\n' | gh secret set GOOGLE_SERVICES_JSON_BASE64 --repo xelnarek/KapiApka19.08
```

PowerShell:

```powershell
$encoded = [Convert]::ToBase64String([IO.File]::ReadAllBytes("app/google-services.json"))
gh secret set GOOGLE_SERVICES_JSON_BASE64 --body $encoded --repo xelnarek/KapiApka19.08
```

The workflow creates the ignored local file from that secret before Firebase validation and Gradle compilation. It never prints the JSON or Base64 value to the build log.

For a local Android build, place the correct file at `app/google-services.json`; `app/.gitignore` keeps it out of commits.

## Release signing is separate

A signed, OAuth-compatible release APK additionally requires the existing release keystore secrets:
- `ANDROID_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

The keystore must use alias `upload`, and its SHA-1 must match the Android OAuth certificate registered in Firebase. Do not commit the keystore or passwords.
