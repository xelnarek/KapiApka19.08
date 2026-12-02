# Podpis Android KapiKluska — zachowanie zgodności aktualizacji

Wersja archiwalna `Kapi1Apka19.08.apk` ma certyfikat podpisu SHA-1:

```
fb687a1e986e3d8e4fc7084c09e14e923998e433
```

SHA-256 tego samego certyfikatu:

```
ba798caa1e8d8040969b38e6757344496620e133f4f72ab7f78a1bf332ebc97b
```

Ten sam SHA-1 jest zarejestrowany w konfiguracji Firebase Android OAuth dla `com.aistudio.kapikluska.kf5f`. Nowe buildy GitHub-hosted używają efemerycznego debug keystore i nie są zgodne z tym certyfikatem. Nie wolno podpisywać aplikacji kluczem innego projektu.

## Przywrócenie oryginalnego klucza

Na komputerze/środowisku, w którym budowano starą aplikację, odszukaj oryginalny plik:

- Windows: `%USERPROFILE%\.android\debug.keystore`
- macOS/Linux: `~/.android/debug.keystore`

Przed użyciem potwierdź jego SHA-1:

```bash
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android
```

Oczekiwany odcisk SHA-1 to dokładnie `fb687a1e986e3d8e4fc7084c09e14e923998e433`.

## GitHub Actions

W repozytorium `xelnarek/KapiApka19.08` otwórz Settings → Secrets and variables → Actions → New repository secret.

Wymagany sekret:

- `KAPI_DEBUG_KEYSTORE_BASE64` — zawartość oryginalnego pliku `debug.keystore` zakodowana Base64.

Opcjonalne sekrety (domyślne wartości dotyczą standardowego Android debug keystore):

- `KAPI_DEBUG_STORE_PASSWORD` — domyślnie `android`
- `KAPI_DEBUG_KEY_ALIAS` — domyślnie `androiddebugkey`
- `KAPI_DEBUG_KEY_PASSWORD` — domyślnie `android`

PowerShell — skopiuj Base64 do schowka, a następnie wklej bezpośrednio do pola GitHub Secret:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | Set-Clipboard
```

Nie umieszczaj pliku keystore, haseł ani ciągu Base64 w repozytorium, issue, czacie ani artefakcie publicznym.

Workflow sprawdza poprawność keystore, podpisuje nim debug APK i odczytuje z gotowego APK oba odciski certyfikatu: SHA-1 oraz SHA-256. SHA-1 jest porównywany z Android OAuth client w `google-services.json`; artefakt otrzyma nazwę `oauth-compatible` tylko przy zgodności. SHA-256 jest wypisywany w podsumowaniu CI, aby można go było zarejestrować w Firebase Console → Project settings → Your apps → Android app → SHA certificate fingerprints. Google Android OAuth identyfikuje klienta przez package name i SHA-1; wpis SHA-256 w Firebase jest dodatkowym odciskiem aplikacji.

## Klucz release

Sekrety `ANDROID_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` dotyczą osobnego klucza release z aliasem `upload`. Nie zastępuj ich kluczem debug, chyba że świadomie planujesz osobną migrację sposobu dystrybucji i podpisu aplikacji.

Jeżeli oryginalny debug keystore zaginął, nie da się go odtworzyć z samego APK. Nowy certyfikat wymaga aktualizacji Android OAuth w Firebase, a zmiana certyfikatu blokuje instalację aktualizacji na istniejącej instalacji podpisanej starym kluczem. Wtedy przed migracją należy wykonać kopię danych lokalnych i uzgodnić plan przejścia.
