# Moduł T1 / MRN — rejestr paczek nietypowych

## Zakres

Moduł T1 jest oddzielony od standardowego rejestru przesyłek i skanowania AWB. Używa własnego modelu, ekranu, ViewModelu i kolekcji Firestore `atypical_records`. Nie zmienia `ScanTab`, `AwbValidator`, `PackageModel` ani kolekcji `packages`.

## Proces operatora

1. Wpisz lub zeskanuj numer T1/MRN.
2. Podaj liczbę colli.
3. Opcjonalnie rozwiń ustawienia dokumentu (typ, strona, uwagi).
4. Zapisz. System tworzy osobny rekord i unikalny numer `KK-NST` dla każdej fizycznej paczki.
5. Szukaj po numerze dokumentu lub KK-NST. Karta dokumentu pokazuje pełne liczniki, niezależne od filtrów.
6. Zmień status konkretnej paczki albo edytuj wspólne dane dokumentu — zmiana dokumentu aktualizuje całą grupę.

## Trwałość i synchronizacja

- Lokalny rejestr i kolejka operacji są przechowywane w SharedPreferences pod kluczem `kapi_t1_register_v4`.
- Każda zmiana stanu zapisuje nowy snapshot lokalny i operację outbox.
- Kolejka obsługuje UPSERT i DELETE; operacje są koalescowane do najnowszej operacji na rekord, a potwierdzone operacje są usuwane dopiero po powodzeniu batcha Firestore.
- Batch ma limit 450 operacji, poniżej limitu Firestore.
- Odczyt z lokalnego cache Firestore nie nadpisuje lokalnego rejestru. Scalanie następuje dopiero po snapshotcie potwierdzonym przez serwer.
- Zdjęcia są przechowywane jako trwałe URI lokalne i celowo nie trafiają do Firestore. Nie są więc współdzielone między urządzeniami.
- Synchronizacja wymaga aktywnej sesji Firebase Authentication. Lokalna sesja operatora nadal pozwala pracować offline; outbox zachowuje zmiany do czasu zalogowania kontem Google.

## Firestore

Kolekcja: `atypical_records`.

Dokument Firestore ma ID równe numerowi KK-NST. Pola: `id`, `documentGroupId`, `documentNumber`, `documentType`, `carrierSide`, `packageIndex`, `packageTotal`, `status`, `notes`, `createdAt`, `updatedAt`, `createdBy`.

Reguły kolekcji zostały dodane do `app/firestore.rules`, a `app/firebase.json` wskazuje ten plik do wdrożenia. Usuwanie po stronie serwera wymaga custom claim `admin=true` lub konta `Xelnarek@gmail.com`. Lokalna rola administratora aplikacji sama w sobie nie jest autoryzacją Firebase.

Wdrożenie reguł po weryfikacji projektu:
```bash
cd app
firebase deploy --only firestore:rules
```

## Testy akceptacyjne przed produkcją

- dodać dokument z 1, 12 i maksymalną liczbą paczek;
- zweryfikować unikalność KK-NST;
- dodać rekord offline, zamknąć aplikację, uruchomić ponownie i sprawdzić kolejkę;
- wrócić online i sprawdzić, czy operacja znika dopiero po potwierdzonym zapisie;
- zasymulować pusty cache Firestore — dane lokalne nie mogą zniknąć;
- zmienić numer/typ/stronę dokumentu i sprawdzić wszystkie paczki w grupie;
- usunąć paczkę offline jako administrator i sprawdzić, że nie wraca po synchronizacji;
- sprawdzić, że skanowanie DHL/FedEx i walidacja AWB działają jak wcześniej.

## Ograniczenia

Ta zmiana nie jest deklaracją testu runtime. Kompilację i testy na docelowym urządzeniu trzeba wykonać w CI/Android Studio. Zmianę reguł Firestore należy wdrożyć do właściwego projektu Firebase po przeglądzie uprawnień.
