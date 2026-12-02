# Model synchronizacji KapiKluska

## Jedno źródło danych
Wszystkie kopie aplikacji korzystają z identyfikatora bazy z `firebase_applet_config.xml`. Aplikacja nie przełącza się automatycznie na bazę `(default)`, ponieważ byłaby to odrębna baza z osobnymi rekordami i regułami.

## Kanał wymiany danych
Synchronizacja między urządzeniami odbywa się przez Firebase. Bezpośrednia synchronizacja Wi-Fi nie jest używana.

- PACZKI: trwała kolejka Room; operacje są potwierdzane po akceptacji przez Firestore.
- T1/MRN: lokalny rejestr oraz trwała kolejka operacji Room.
- GATE: lokalny rejestr i transactional outbox; zmiany są wysyłane do Firestore, zdjęcia do Firebase Storage.
- Obecność: kolekcja `active_users`, aktualizowana heartbeat'em i czyszczona przy odłączeniu sesji.

## Sesja urządzenia
Google Auth i sesja anonimowa Firebase są poprawnymi sesjami transportowymi dla stanowisk magazynowych. Sesja anonimowa nie otrzymuje uprawnień administratora. Nadawanie ról GATE pozostaje ograniczone regułami serwera.

## Zachowanie offline
Brak Internetu nie usuwa lokalnych danych ani oczekujących operacji. Po odzyskaniu sieci aplikacja ponawia kolejki do tej samej skonfigurowanej bazy. Status LIVE jest pokazywany dopiero po potwierdzeniu połączenia z serwerem, nie tylko po uzyskaniu UID.

## Granice bezpieczeństwa
Sesje anonimowe są uwierzytelnione, ale nie są tożsamością pracownika. Reguły magazynowe dopuszczają takie sesje do operacji roboczych. Przed produkcyjnym udostępnieniem aplikacji poza zaufanymi urządzeniami należy włączyć egzekwowanie Firebase App Check i wdrożyć serwerowe przypisywanie urządzeń/tenantów. Reguły administracyjne nie są nadawane przez klienta.