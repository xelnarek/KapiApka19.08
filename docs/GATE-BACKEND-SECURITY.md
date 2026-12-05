# GATE — granica bezpieczeństwa backendu

## Cel

GATE jest odrębną domeną operacyjną. Nie zapisuje danych do `packages`, `atypical_records` (T1/MRN) ani `audit_logs` KapiKluska. Kolekcje chmurowe GATE są osobne:

- `gate_deliveries`
- `gate_units`
- `gate_dispatches`
- `gate_dispatch_units`
- `gate_audit`

Każdy dokument operacyjny musi zawierać `tenantId`. Identyfikator tenant nie może pochodzić z formularza operatora — backend przypisuje go z uwierzytelnionych custom claims.

## Reguły Firestore

Dostęp do odczytu wymaga serwerowo nadanych Firebase custom claims:

- `gateAccess: true`
- `gateTenant: "<tenant-id>"`
- `gateRole: "operator" | "supervisor" | "manager"`

Reguły nie dopuszczają bezpośredniego zapisu z klienta do kolekcji GATE. Zapis ma być wykonywany przez zaufane funkcje backendowe z Firebase Admin SDK. Zapobiega to obchodzeniu walidacji przez zmodyfikowaną aplikację, fałszowaniu tenantId i pomijaniu dziennika audytowego.

Claims nadaje wyłącznie zaufany proces administracyjny po weryfikacji tożsamości i przypisaniu pracownika do tenant. Nie wolno nadawać ich z aplikacji mobilnej ani na podstawie pola profilu użytkownika.

## Wymagania dla backendu — kolejny etap

1. Każda funkcja sprawdza Firebase ID token, `gateAccess`, `gateTenant` i rolę.
2. Backend bierze tenant wyłącznie z tokenu, nie z payloadu klienta.
3. Rejestracja jednostki wymaga istniejącego kodu E-Bramy; backend wymusza unikalność kodu w obrębie rejestru.
4. Operacje wydania i skanu załadunku wykonują transakcje Firestore.
5. Każda zmiana stanu dopisuje zdarzenie do `gate_audit`; klient nie może edytować ani usuwać historii.
6. Zmiany stanu są walidowane po stronie serwera: jednostka nie może być przypisana do dwóch aktywnych wydań, a skan musi należeć do wskazanego wydania.
7. Role: operator — przyjęcie i skan; supervisor — obsługa wyjątków; manager — ponowne otwarcie zamkniętego wydania z obowiązkowym powodem.
8. Załączniki fotograficzne przechowują metadane w GATE; pliki trafiają do odrębnej ścieżki Storage z kontrolą tenant i retencją.

## Ważne ograniczenie

Obecny GATE v1 działa na lokalnym SQLite. Dodane reguły tworzą bezpieczną granicę dla przyszłego backendu, ale same nie tworzą synchronizacji, kont GATE, custom claims, Cloud Functions ani kopii zapasowych. Nie wolno włączać trybu wieloużytkownikowego, dopóki backend i provisioning ról nie zostaną wdrożone i przetestowane.

## Uwaga bezpieczeństwa istniejącej aplikacji

W dotychczasowych regułach KapiKluska znajdują się szerokie publiczne uprawnienia dla części kolekcji. Ten etap ich nie zmienia, aby nie wywołać regresji w działających modułach. Wymagają osobnego audytu i migracji z testami regresji.
