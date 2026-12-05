# KapiKluska — audyt jakości i plan hardeningu

**Data:** 2026-12-02  
**Repozytorium:** `xelnarek/KapiApka19.08`  
**Sprawdzony commit main:** `0a6d62dc6fa46afe2a1276c3fb1acfb2c6030be6`

## 1. Stan potwierdzony

- Najnowszy workflow Android APK Build dla main zakończył się sukcesem: run [46979921316](https://github.com/xelnarek/KapiApka19.08/actions/runs/46979921316).
- Job Android wykonał testy jednostkowe i `assembleDebug`; job `firestore-rules` wykonał testy reguł Firestore/Storage na emulatorach.
- Moduł PACZKI ma lokalny snapshot w SharedPreferences, trwałą kolejkę operacji Room, retry/backoff, potwierdzanie rewizji i scalanie snapshotów Firestore.
- GATE ma oddzielny SQLite z outboxem, synchronizację Firestore/Storage i osiem strumieni realtime.
- T1/MRN ma oddzielny model danych i lokalny rejestr operacji.
- GATE ma już responsywny układ mobilny i testy reguł obecności kierowcy oraz normalizacji tablic.

## 2. Blokada bieżącego APK — Google OAuth

Ostatni build **nie jest zgodny z Google OAuth**. Workflow jawnie wykrył brak sekretu `KAPI_DEBUG_KEYSTORE_BASE64`, użył tymczasowego klucza runnera i opublikował artefakt oznaczony `test-only-google-login-not-configured`.

- SHA-1 faktycznego podpisu ostatniego APK: `5a7b65d143fca7048c2f1b2d20250f960d112d13`.
- SHA-1 oczekiwany przez Firebase Android OAuth: `fb687a1e986e3d8e4fc7084c09e14e923998e433`.
- Zgodny APK nie został opublikowany; build release został pominięty, bo sekret podpisujący nie był skonfigurowany.

Wniosek: zielony status kompilacji nie oznacza sprawnego logowania Google. Sekret trzeba dodać w ustawieniach GitHub Actions repozytorium; nie wolno umieszczać pliku keystore w repozytorium.

## 3. Priorytety ryzyka

### P0 — autoryzacja administratora
W kodzie klienta znajduje się stałe hasło lokalnego administratora, a flaga `isAdminState` jest stanem aplikacji. Taki mechanizm nie może być granicą bezpieczeństwa: kod APK można odczytać i zmodyfikować. Uprawnienia administracyjne należy oprzeć na zweryfikowanej tożsamości Firebase i serwerowym wpisie `admins/{uid}` lub custom claims. UI może ukrywać funkcje, ale Firestore Rules muszą pozostać ostatecznym egzekutorem uprawnień. Migracja musi zachować bezpieczną ścieżkę odzyskania konta właściciela.

### P1 — odporność synchronizacji
- Snapshot PACZKI i Room outbox nie są jedną transakcją; testować przerwanie procesu między ich zapisami.
- Retry PACZKI w ViewModel działa, gdy proces aplikacji jest aktywny. Trwałe wznowienie po zamknięciu aplikacji wymaga WorkManagera lub równoważnego mechanizmu.
- Konflikty dwóch operatorów edytujących ten sam rekord wymagają jawnej polityki wersjonowania.
- Globalna unikalność aktywnej tablicy w GATE wymaga atomowej rezerwacji po stronie serwera; lokalna walidacja nie chroni przed równoczesnym zapisem z drugiego urządzenia.

### P1 — podpis i dystrybucja
Dodać/zweryfikować sekret oryginalnego klucza, zbudować APK i sprawdzić SHA-1/SHA-256 gotowego pliku. Zachować identyczny certyfikat, jeśli APK ma aktualizować istniejącą instalację. Nie używać debug keystore jako docelowego klucza Google Play.

### P2 — wydajność i stabilność
- Dodać pomiary czasu startu, czasu skanu AWB, OCR, zapisu lokalnego, uploadu zdjęć i synchronizacji.
- Zmierzyć zachowanie przy dużej liczbie paczek, historii i zdjęć; dopiero na podstawie pomiarów wprowadzać paginację, indeksy i ograniczenia listenerów.
- Sprawdzić lifecycle kamer, skanerów, listenerów i callbacków sieciowych; brak wycieków po zmianie modułu i powrocie do ekranu.
- Uruchamiać Android Lint i testy instrumentacyjne; obecny CI nie wykonuje testów na fizycznym Poco F6.

### P2 — UX i dostępność
- Spójny status połączenia: sieć, konto, Firestore server-ack, kolejka i błąd jako oddzielne stany.
- Czytelne błędy zamiast cichego `runCatching`; operator ma wiedzieć, czy operacja jest lokalna, wysłana, czy potwierdzona.
- Testy ekranów na wąskim telefonie, dużej czcionce, orientacji poziomej i TalkBack.
- Zachować polskie nazwy, skróty AWB i workflow magazynowy; nie zmieniać reguł biznesowych bez testu regresji.

## 4. Kolejność wdrażania

1. Ustabilizować podpis APK i logowanie Google — bez tego nie da się wiarygodnie testować pracy wielu użytkowników na aktualnym buildzie.
2. Zabezpieczyć autoryzację administratora po stronie Firebase, z testami reguł i procedurą odzyskania.
3. Wzmocnić trwałość synchronizacji PACZKI/T1/GATE, w tym WorkManager, idempotencję i zmianę konta.
4. Dodać atomową rezerwację aktywnego kierowcy/tablicy i test dwóch równoległych klientów.
5. Wprowadzić pomiary wydajności i zoptymalizować wąskie gardła na podstawie danych.
6. Dokończyć przegląd UX, dostępności, skanowania/OCR, zdjęć, raportów, eksportu/importu i drukowania Zebra.

## 5. Zasada wdrożeniowa

Nie scalać dużych zmian bezpośrednio do `main`. Każdy etap: osobna gałąź/PR, testy regresji, kontrola diffu, zielony CI, dopiero potem merge. Nie deklarować poprawnego działania logowania, synchronizacji ani wydruku bez odpowiedniego testu integracyjnego na urządzeniu/usłudze docelowej.
