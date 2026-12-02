# Model synchronizacji KapiKluska

## Kanoniczny projekt i baza danych

Konfiguracja produkcyjna aplikacji mobilnej ma jedno źródło prawdy:

- Firebase project: `kapi-kluszka`
- Storage bucket: `kapi-kluszka.firebasestorage.app`
- Firestore database: `ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8`

Android pobiera te wartości z zasobów aplikacji. `FirestoreDatabaseProvider` weryfikuje projekt, bucket i identyfikator nazwanej bazy przed zwróceniem klienta. Nie wolno automatycznie przełączać się na inną bazę ani na `(default)`.

## Zakres synchronizacji Android

Wszystkie mobilne moduły korzystają z tego samego providera Firestore:

- PACZKI: trwała kolejka Room; operacje są potwierdzane po akceptacji przez Firestore.
- T1/MRN: lokalny rejestr oraz trwała kolejka operacji Room; kolekcja `atypical_records`.
- GATE: lokalny rejestr i transactional outbox; zmiany są wysyłane do Firestore, zdjęcia do Firebase Storage.
- Obecność: kolekcja `active_users`, aktualizowana heartbeat'em i czyszczona przy odłączeniu sesji.

Synchronizacja między urządzeniami Android odbywa się przez wskazany projekt i nazwaną bazę. Bezpośrednia synchronizacja Wi-Fi nie jest używana.

## Panel administracyjny — ważne rozróżnienie

Są dwa różne tryby panelu:

1. **Panel osadzony w aplikacji Android** (`app/src/main/assets/admin_panel.html`) pobiera i zmienia dane PACZKI przez `AndroidBridge`. Mostek wywołuje natywny ViewModel, a ten korzysta z kanonicznego providera Firestore. Sam HTML nie powinien uruchamiać alternatywnego klienta Firebase.
2. **Samodzielny panel WWW** (`app/KapiKluska_Web_Admin_Standalone.html`) nadal używa webowego klienta Firebase dla bazy `(default)`. Jest to odrębna baza i nie jest obecnie wspólnym źródłem danych z Androidem. Etykieta panelu musi nadal jasno oznaczać ten tryb jako oddzielny; nie wolno pokazywać go jako synchronizacji Android LIVE.

Nie zmieniamy samodzielnego panelu na bezpośrednie połączenie z nazwaną bazą bez zatwierdzonego rozwiązania serwerowego i testów. Nie należy traktować webowego klienta `firebase.firestore()` jako połączenia z bazą nazwaną.

## Sesja i uprawnienia

Google Auth i sesja anonimowa Firebase są obecnie używane jako sesje transportowe dla stanowisk magazynowych, zgodnie z regułami danego modułu. Sesja anonimowa nie jest tożsamością pracownika i nie może otrzymywać uprawnień administratora. Uprawnienia administracyjne muszą być egzekwowane po stronie serwera, a nie wyłącznie w UI.

## Zachowanie offline

Brak Internetu nie powinien usuwać lokalnych danych ani oczekujących operacji. Po odzyskaniu sieci aplikacja ponawia kolejki do tej samej skonfigurowanej bazy. Status LIVE może być pokazywany dopiero po potwierdzeniu połączenia z serwerem, nie tylko po uzyskaniu UID.

## Bezpieczna procedura zmian produkcyjnych

1. Ustalić aktywny projekt, bazę i release reguł w Firebase Console/API.
2. Wykonać eksport/backup Firestore oraz kopię Firebase Storage.
3. Porównać aktywne reguły z `firestore.rules` i wykonać testy emulatora.
4. Dopiero po akceptacji wdrażać reguły na dokładnie wskazaną bazę przez kontrolowany workflow.
5. Zweryfikować aktywny release po wdrożeniu.
6. Przeprowadzić test dwóch oddzielnych instalacji Android: zapis, odczyt, edycja, konflikt, tryb offline, ubijanie procesu i ponowne połączenie.

Nie usuwać bazy, nie tworzyć nowej bazy produkcyjnej i nie migrować dokumentów bez potwierdzonego backupu oraz planu odtworzenia.

## Ograniczenia wymagające osobnego etapu

Sesje anonimowe są uwierzytelnione, ale nie identyfikują pracownika. Reguły magazynowe dopuszczają takie sesje do operacji roboczych. Przed produkcyjnym udostępnieniem aplikacji poza zaufanymi urządzeniami należy dokończyć egzekwowanie App Check oraz serwerowe przypisywanie urządzeń/tenantów. Publiczny panel WWW wymaga osobnego, uwierzytelnionego API do tej samej nazwanej bazy, zanim będzie można uznać go za część wspólnej synchronizacji.
