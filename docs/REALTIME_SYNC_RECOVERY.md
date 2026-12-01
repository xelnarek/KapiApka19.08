# Realtime sync recovery — wdrożenie kf5f

## Architektura

- Android Paczki i GATE używają projektu `kapi-kluska` i bazy `(default)`.
- Firebase SDK utrzymuje pamięć podręczną i kolejkę oczekujących zapisów podczas utraty sieci.
- GATE zapisuje operacje w SQLite i wysyła je przez outbox po odzyskaniu połączenia.
- Snapshot listenery PACZKI i GATE wysyłają zmiany natychmiast po potwierdzeniu przez serwer.

## Ograniczenie

Kompletna produkcja wymaga poprawnie ustawionych Firestore Rules i Autentykacji Google. Repozytorium nie może samodzielnie zmienić ustawień projektowych Firebase.

## Deployment

Po pushu GitHub Actions buduje aplikację i testuje Firestore Emulator. Publikacja podpisanego release wymaga GitHub Secrets:

- `ANDROID_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

Odcisk podpisu musi odpowiadać odciskowi OAuth Android z Firebase.
