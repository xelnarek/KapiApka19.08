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

## APK typu release zgodny ze starą instalacją

Workflow buduje `assembleRelease` i publikuje plik tylko wtedy, gdy SHA-1 rzeczywistego podpisu APK jest identyczny z SHA-1 Android OAuth zapisanym w konfiguracji Firebase dla tego pakietu.

Kolejność wyboru klucza w CI:

1. Jeżeli skonfigurowano `ANDROID_KEYSTORE_BASE64`, `STORE_PASSWORD` i `KEY_PASSWORD`, workflow sprawdza alias `upload` i używa dedykowanego klucza release. Ten klucz może aktualizować starą instalację tylko wtedy, gdy ma ten sam certyfikat SHA-1 co stara aplikacja.
2. W przeciwnym razie, jeśli skonfigurowano `KAPI_DEBUG_KEYSTORE_BASE64`, workflow używa oryginalnego klucza Kapi także do wariantu `release`. APK jest wtedy nie-debugowalny, ale zachowuje tożsamość podpisu starej instalacji. To wydanie przeznaczone do prywatnego sideloadingu i aktualizacji istniejącej instalacji — nie do publikacji w Google Play.
3. Jeżeli nie ma żadnego z tych kluczy, workflow nie publikuje APK udającego kompatybilny. Debug APK pozostaje oznaczony jako test-only.

Dla oryginalnego klucza wystarczy wymagany sekret `KAPI_DEBUG_KEYSTORE_BASE64`; pozostałe wartości KAPI_DEBUG_* są opcjonalne, jeśli klucz używa standardowego aliasu i haseł Android Debug. Workflow przekazuje ścieżkę, alias i hasła do Gradle również dla wariantu release, a następnie odczytuje z gotowego APK SHA-1 i SHA-256. Artefakt kompatybilny jest publikowany wyłącznie po dopasowaniu SHA-1.

## SHA w Google/Firebase

Dla Firebase Google Sign-In wymagany jest wpis Android OAuth Client z dokładnym package name `com.aistudio.kapikluska.kf5f` i SHA-1 certyfikatu, którym faktycznie podpisano instalowany APK. SHA-256 warto również zarejestrować w Firebase Console → Project settings → Your apps → aplikacja Android → SHA certificate fingerprints dla usług korzystających z tego odcisku (np. weryfikacji integralności). Gdy włączasz dostawcę Google lub dodajesz/zmieniasz SHA-1, pobierz aktualny `google-services.json` zawierający klienta OAuth i zaktualizuj `config/firebase-android-google-services.json` w repozytorium. Sam odcisk SHA-256 nie zastępuje wymaganego SHA-1 dla Google Sign-In.

Nie udostępniaj plików keystore, haseł ani wartości Base64 w repozytorium, issue, czacie lub artefakcie publicznym.

Jeżeli oryginalny debug keystore zaginął, nie da się go odtworzyć z samego APK. Inny certyfikat blokuje instalację aktualizacji na istniejącej instalacji podpisanej starym kluczem. W takim przypadku wymagany jest kontrolowany plan migracji: kopia danych, nowy certyfikat zarejestrowany w Firebase/Google OAuth i ponowna instalacja aplikacji.
