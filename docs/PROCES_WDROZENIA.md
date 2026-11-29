# KapiKluska — procedura wdrożenia klienta

Wersja robocza do uzupełnienia po pierwszym pilotażu. Nie traktować jako instrukcji potwierdzającej gotowość każdego środowiska.

## Etap 1 — rozpoznanie procesu

Przed wyceną zebrać:
- nazwę i typ działalności klienta,
- liczbę użytkowników, stanowisk i urządzeń,
- wolumen operacji dziennie i miesięcznie,
- źródła importu danych,
- wymagane formaty plików,
- wykorzystywane skanery i drukarki,
- wymagane raporty i role,
- jakość i dostępność sieci Wi-Fi / LAN,
- wymagania dotyczące retencji, backupu i dostępu do danych.

## Etap 2 — uzgodnienie zakresu

Przygotować kartę wdrożenia z:
- funkcjami objętymi pilotażem,
- wyłączeniami i ograniczeniami,
- liczbą kont,
- środowiskiem i odpowiedzialnością za infrastrukturę,
- terminem i ceną,
- kryteriami akceptacji,
- osobą kontaktową po stronie klienta.

## Etap 3 — przygotowanie środowiska

- Utworzyć odrębne środowisko klienta lub zatwierdzoną separację danych.
- Skonfigurować uwierzytelnianie i role po stronie serwera.
- Nie używać wspólnych haseł administratora.
- Nie umieszczać sekretów w repozytorium ani w APK.
- Skonfigurować kopie zapasowe i przetestować odtworzenie.
- Ustalić właściciela projektu Firebase i procedurę przekazania dostępu.
- Sprawdzić wymagane uprawnienia Androida i dostępność usług.

## Etap 4 — konfiguracja i dane

- Utworzyć konta użytkowników i role.
- Zaimportować próbkę danych.
- Zweryfikować mapowanie pól, walidacje i duplikaty.
- Uzgodnić formaty raportów i eksportu.
- Przeprowadzić test OCR na rzeczywistych, lecz uzgodnionych dokumentach.
- Potwierdzić, że dane klienta nie mieszają się z danymi innych środowisk.

## Etap 5 — testy akceptacyjne

Klient i wdrażający wspólnie potwierdzają:
- logowanie i role,
- import i OCR,
- skanowanie,
- tworzenie i aktualizację rekordów,
- synchronizację między użytkownikami,
- pracę offline i synchronizację po powrocie sieci,
- historię i raporty,
- eksport i odtworzenie danych,
- panel WWW,
- drukowanie — tylko jeśli zostało objęte i przetestowane na urządzeniu klienta.

Wyniki testów zapisać w protokole. Błędy krytyczne blokują odbiór.

## Etap 6 — szkolenie

- administrator: konta, role, backupy, eksport i procedura awaryjna,
- operator: import, OCR, skanowanie, tracking, historia i praca offline,
- kierownik: raporty, kontrola i eksport.

## Etap 7 — uruchomienie produkcyjne

- potwierdzić akceptację,
- przekazać instrukcję i kontakt do wsparcia,
- ustalić godziny i kanał zgłoszeń,
- ustalić harmonogram aktualizacji,
- wykonać kopię przed zmianami produkcyjnymi,
- monitorować pierwsze dni pracy.

## Etap 8 — zakończenie pilotażu

- podsumować wyniki i zgłoszenia,
- potwierdzić zakres dalszej licencji,
- rozliczyć pilotaż,
- w przypadku rezygnacji: uzgodnić eksport danych, okres retencji, cofnięcie dostępów i bezpieczne usunięcie danych zgodnie z umową.

## Protokół odbioru

| Obszar | Wynik | Uwagi |
|---|---|---|
| Konta i role | Do wypełnienia | |
| Import / OCR | Do wypełnienia | |
| Skanowanie | Do wypełnienia | |
| Synchronizacja | Do wypełnienia | |
| Offline / online | Do wypełnienia | |
| Raporty / historia | Do wypełnienia | |
| Eksport / backup / odtworzenie | Do wypełnienia | |
| Panel WWW | Do wypełnienia | |
| Drukowanie | Do wypełnienia / poza zakresem | |
| Akceptacja klienta | Do podpisania | |
