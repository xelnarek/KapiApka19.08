# Synchronizacja PACZKI + GATE — aktualny audyt i wymagania

> Stan sprawdzony na `main` w commicie `0a6d62dc6fa46afe2a1276c3fb1acfb2c6030be6` (2026-12-02). Ten dokument zastępuje wcześniejszy opis, który nie uwzględniał już wdrożonej kolejki Room.

## Co jest już zaimplementowane

### PACZKI
- Lokalny stan przychodzących paczek, historii i ostatniej potwierdzonej migawki jest odtwarzany z `SharedPreferences` (`dta_warehouse_packages`) i zapisywany przez `commit()`.
- Operacje zapisu/usunięcia są buforowane w trwałej kolejce Room (`kapikluska_sync_queue.db`), z identyfikatorem rewizji, scalaniem kolejnych zmian dla tego samego dokumentu, retry/backoff i usuwaniem wpisu dopiero po potwierdzeniu odpowiedniej rewizji.
- Migawki Firestore zawierają metadane cache/server. Dane lokalne z oczekującymi zmianami są scalane z danymi zdalnymi przez `PackageOfflineSnapshotMerger`.
- Synchronizacja jest wznawiana po zmianie stanu sieci, sesji Firebase, przełączeniu trybu chmury i cyklicznej próbie w aktywnym `AppViewModel`.
- Kolejka Room obejmuje także audyt, role GATE oraz operacje T1/MRN.

### GATE
- GATE ma oddzielną bazę SQLite (`gate_operations.db`, schema version 7), tabele operacyjne i lokalny `gate_sync_outbox`.
- `GateCloudSyncRepository` wysyła operacje i zdjęcia do Firestore/Storage oraz utrzymuje nasłuchy realtime dla ośmiu kolekcji.
- GATE i PACZKI pozostają odseparowane — nie wolno scalać ich w jedną kolekcję ani wspólny model danych.

### Testy i ograniczenia
- Istnieją testy kolejki Room (koalescencja rewizji, potwierdzanie, backoff, czyszczenie kolekcji i migracja T1), testy scalania migawek oraz testy reguł Firestore/Storage na emulatorach.
- CI sprawdza kompilację APK, testy jednostkowe i reguły bezpieczeństwa Firebase. Testy emulatorowe potwierdzają zachowanie reguł i wybrane scenariusze realtime; nie zastępują testów dwóch rzeczywistych instalacji Androida.
- Zapis lokalnego snapshotu PACZKI w SharedPreferences i wpisu w Room nie jest jedną wspólną transakcją bazodanową. Należy przetestować przerwanie procesu dokładnie pomiędzy tymi operacjami.
- Automatyczne ponawianie PACZKI w aktywnym ViewModel nie jest równoznaczne z gwarantowanym background sync po zamknięciu procesu. Do tego potrzebny jest trwały koordynator, np. WorkManager, z warunkami sieci i sesji.
- Konflikty edycji tego samego dokumentu przez dwóch operatorów muszą mieć jawny, testowany porządek rozstrzygania; sama kolejność snapshotów nie jest polityką konfliktów.
- Kontrola duplikatu tablicy rejestracyjnej GATE w lokalnym rejestrze nie stanowi globalnej blokady dwóch równoczesnych meldunków z różnych urządzeń.

## Wymagania dalszego hardeningu

1. PACZKI: przetestować awarię procesu między aktualizacją lokalnego snapshotu i zapisem outbox; następnie przenieść lokalny stan i outbox do wspólnej transakcyjnej bazy Room albo wprowadzić odtwarzalny journal.
2. PACZKI/T1/GATE: zapewnić trwałe wznowienie synchronizacji po zamknięciu procesu, restarcie telefonu i zmianie konta; nie usuwać operacji przed server acknowledgement.
3. Konflikty: określić wersjonowanie, autora, czas serwera i deterministyczną politykę konfliktu dla każdego typu rekordu.
4. GATE: globalna rezerwacja/unikalność aktywnej tablicy rejestracyjnej musi być atomowa po stronie serwera; dodać test współbieżności dwóch klientów.
5. Zdjęcia: testować upload przerwany w połowie, ponowienie, usunięcie rekordu i osierocone pliki Storage.
6. Status UI: pokazywać osobno stan sieci, sesji, potwierdzenie serwera, liczbę operacji oczekujących, błędy i czas ostatniego potwierdzonego sync.
7. Testy: dwa niezależne klienty Android/Firebase, restart procesu offline, reconnect, konflikt edycji, zmiana konta, duplikaty, awarie częściowe i duże zbiory danych.

## Kryteria akceptacji

- A zapisuje PACZKĘ; B otrzymuje zmianę realtime bez ręcznego odświeżania.
- B zmienia status; A widzi zmianę; równoczesna edycja daje powtarzalny, opisany rezultat.
- A wykonuje offline create/update/history/delete, wymusza zamknięcie procesu i uruchamia aplikację ponownie offline — dane i kolejka pozostają.
- Po odzyskaniu sieci operacje są wysyłane idempotentnie; kolejka znika dopiero po potwierdzeniu serwera; B widzi zmianę.
- Analogiczne testy dla GATE (deliveries, units, dispatches, checklisty, statusy, zdjęcia, kierowcy) i T1/MRN.
- Dwa urządzenia nie mogą równocześnie utworzyć aktywnego meldunku dla tej samej znormalizowanej tablicy.
- Zmiana konta nie przenosi lokalnych oczekujących operacji do niewłaściwego workspace ani UID.

**Uwaga:** ten dokument jest audytem i specyfikacją. Nie oznacza, że wymienione luki zostały już naprawione.
