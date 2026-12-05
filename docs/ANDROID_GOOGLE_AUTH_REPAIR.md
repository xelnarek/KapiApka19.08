# KapiKluska — Android Google sign-in and realtime sync deployment

## Wdrożona konfiguracja

- Aktywny identyfikator aplikacji: `com.aistudio.kapikluska.kf5f`
- Projekt Firebase: `kapi-kluska`
- Android App ID: `1:779943838263:android:2e1f7946052cc93fc8f5b2`
- Firestore: baza domyślna `(default)`
- PACZKI i GATE korzystają z tego samego projektu Firebase
- Google logowanie i synchronizacja wymagają poprawnego SHA-1 pakietu `kf5f`

## Bezpieczny status wdrożenia

Najpierw sprawdź zgodność podpisu Android z SHA-1 zarejestrowanym w Firebase:

```text
FB:68:7A:1E:98:6E:3D:8E:4F:C7:08:4C:09:E1:4E:92:39:98:E4:33
```

Jeśli APK jest podpisany innym kluczem, Google sign-in nie zadziała i zmiany offline nie zostaną autoryzowane.

## Firebase Console

- Authentication → Sign-in method → Google: włączone
- Firestore: włączona baza `(default)`
- Storage: bucket `kapi-kluska.firebasestorage.app`
- App Check: włączone tylko wtedy, gdy Android znany Debug/Play Integrity token jest zarejestrowany
- Firestore i Storage rules muszą pozwalać zalogowanym użytkownikom na operacje GATE i PACZKI

## Test instalacji

1. Zainstaluj APK z podpisem FB687A1E986E3D8E4FC7084C09E14E923998E433.
2. Zaloguj się kontem Google na dwóch urządzeniach.
3. Dodaj zmianę PACZKI i potwierdź natychmiastowy widok na drugim urządzeniu.
4. Dodaj zmianę GATE i potwierdź ją na drugim urządzeniu.
5. Wyłącz internet na jednym urządzeniu, wykonaj zmianę, przywróć internet i sprawdź kolejkowanie oraz brak duplikatów.

Nie należy uważać kompilacji za potwierdzenie działania wieloużytkownikowego — wymagany jest test dwóch fizycznych urządzeń.
