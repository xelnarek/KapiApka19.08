# Synchronizacja PACZKI + GATE — analiza i wymagania implementacyjne

## Potwierdzone w kodzie na `main`

### PACZKI
- `AppViewModel` przechowuje `_localInbound` i `_localHistory` jako `MutableStateFlow` z pustymi listami początkowymi; dane w trybie offline są zatem tylko w RAM i znikają po zabiciu procesu/ponownym uruchomieniu.
- Widoki offline przełączają się na te listy; `toggleCloudOnlineMode()` próbuje wysyłać te listy przy ponownym włączeniu, ale to nie jest trwały outbox.
- `FirestoreRepository.insertPackage/updatePackage/deletePackage` są opakowane w `runCatching` i w wielu ścieżkach zwracają bez rezultatu/diagnostyki. Błędy zapisu mogą zostać niezauważone.
- PACZKI używa listenerów Firestore dla zalogowanego użytkownika (strumień dokumentów); wyłączanie trybu online w UI nie powinno być utożsamiane z brakiem sieci.

### GATE
- GATE ma SQLite i outbox, a `GateCloudSyncRepository` ma strumienie realtime dla kolekcji oraz mechanizm flush/pull.
- GATE ma bardziej rozbudowaną warstwę offline niż PACZKI, lecz wymaga testów konfliktów, awarii częściowych, zmiany konta i restartu aplikacji.

## Cel wdrożenia (nie zmieniać bez uzgodnienia schematu Firebase)
1. PACZKI: trwały lokalny magazyn (Room/SQLite lub istniejący datastore) i outbox operacji; każde utworzenie/zmiana/status/przeniesienie do historii/usunięcie zapisuje lokalnie atomowo.
2. PACZKI: worker/koordynator flush outbox po odzyskaniu sieci i zalogowaniu; retry z backoffem; idempotency key; nie usuwać operacji z outbox przed potwierdzeniem serwera.
3. Realtime: snapshoty Firestore są źródłem zmian zdalnych; status metadata cache/server; nie nadpisywać lokalnych zmian oczekujących na potwierdzenie.
4. Konflikty: pola updatedAt/server timestamp, identyfikator autora, wersja rekordu; reguła konfliktu jasno zdefiniowana i testowana, nie polegać na przypadkowej kolejności.
5. GATE: zachować outbox i SQLite, dopasować retry/konflikty, sprawdzić propagację wszystkich kolekcji i zdjęć; nie łączyć GATE i PACZKI w jedną kolekcję.
6. Status UI: online/offline, konto/UID, lokalne operacje oczekujące, ostatni potwierdzony sync, liczba błędów; nie wyświetlać „synchronizacja zakończona” przed potwierdzeniem.
7. Bezpieczeństwo: sprawdzić Firestore Rules, dostęp użytkowników do wspólnego workspace, UID i uprawnienia; nie logować tokenów ani sekretów.

## Testy akceptacyjne (Firebase Emulator; co najmniej 2 authenticated clients)
- A zapisuje PACZKI; B widzi zmianę realtime bez ręcznego odświeżania.
- B zmienia status; A widzi aktualizację; równoczesne edycje konfliktowe mają deterministyczny rezultat.
- A offline tworzy, aktualizuje, przenosi do historii i usuwa rekordy; zamknięcie procesu; ponowne uruchomienie offline zachowuje stan i outbox.
- Po odzyskaniu sieci operacje są wysyłane dokładnie raz (idempotentnie); outbox znika dopiero po server ack; B otrzymuje aktualizacje.
- Analogiczny zestaw dla GATE: deliveries, units, dispatches, checklisty, statusy, zdjęcia, zmiana konta, restart offline.
- Zasady dostępu testują użytkownika bez uprawnień, użytkownika dopuszczonego i administratora.

## Ważne
Ten dokument jest audytem i specyfikacją, nie implementacją ani potwierdzeniem testów. Nie deklarować naprawy synchronizacji, dopóki powyższe testy nie przejdą.
