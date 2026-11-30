# KapiKluska — mobilny system operacji magazynowych

KapiKluska to aplikacja Android rozwijana z myślą o obsłudze operacji magazynowych i przesyłek. Projekt obejmuje aplikację mobilną oraz panel WWW.

## Zakres produktu

Według testów operacyjnych właściciela projektu dostępne są m.in.:

- import danych przesyłek i obsługa OCR/skanowania,
- tracking i historia operacji,
- walidacja danych oraz blokowanie duplikatów,
- synchronizacja danych pomiędzy użytkownikami w czasie rzeczywistym,
- praca online i offline oraz automatyczna synchronizacja po odzyskaniu połączenia,
- raporty i eksport/import danych,
- komendy głosowe,
- panel WWW i administracja użytkownikami,
- automatyczne kopie zapasowe.

**Drukowanie Zebra ZM600:** funkcja została zaimplementowana, ale przed ofertowaniem jej jako sprawdzonej funkcji należy wykonać test fizycznego wydruku na docelowej drukarce.

## Status komercyjny

Produkt jest używany operacyjnie przez właściciela. Nie oznacza to jeszcze, że został niezależnie zweryfikowany w środowisku każdego potencjalnego klienta. Przed wdrożeniem u nowej firmy należy przeprowadzić pilotaż, konfigurację i testy akceptacyjne.

Na obecnym etapie przygotowywane są:
- instrukcja użytkownika,
- powtarzalny proces wdrożenia,
- model licencjonowania i obsługi,
- pakiet demonstracyjny i sprzedażowy.

## Ważne informacje dla wdrożenia

KapiKluska korzysta z usług i konfiguracji zewnętrznych. Przed przekazaniem aplikacji klientowi należy ustalić właściciela i administratora projektu Firebase, zasady dostępu, koszty usług, politykę retencji danych, kopie zapasowe oraz sposób przenoszenia lub separowania danych klientów.

Nie umieszczaj w repozytorium kluczy API, haseł, tokenów, plików konfiguracyjnych produkcyjnego Firebase ani danych osobowych i danych przesyłek.

## Kontakt / demonstracja

Dane kontaktowe i warunki handlowe należy uzupełnić przed publikacją oferty. Nie publikuj w repozytorium prywatnego numeru telefonu, adresów e-mail ani danych klientów bez świadomej decyzji.

## Repozytorium

Kod źródłowy jest rozwijany w tym repozytorium. Sam dostęp do repozytorium nie oznacza udzielenia licencji komercyjnej ani przeniesienia praw autorskich. Warunki wykorzystania kodu muszą zostać określone odrębną umową.

## Materiały komercjalizacji

- [Pakiet sprzedażowy](docs/PAKIET_SPRZEDAZOWY.md)
- [Strategia abonamentu i wykupu](docs/STRATEGIA_ABONAMENT_I_WYKUP.md)
- [Proces wdrożenia](docs/PROCES_WDROZENIA.md)
- [Szablon instrukcji użytkownika](docs/INSTRUKCJA_UZYTKOWNIKA_SZABLON.md)
- [Data room i metryki dla nabywcy](docs/DATA_ROOM_I_METRYKI.md)
- [Załącznik technologiczny — audyt APK](docs/ZAŁĄCZNIK_TECHNOLOGICZNY_AUDYT_APK.md)
- [Miesięczna karta metryk CSV](docs/KARTA_METRYK_MIESIECZNYCH.csv)


## Moduł T1 / MRN

Rejestr paczek nietypowych jest odseparowany od standardowego skanowania AWB. Każda fizyczna paczka otrzymuje numer KK-NST; dokument może grupować wiele paczek. Rejestr ma własną kolejkę offline/online i kolekcję Firestore `atypical_records`. Szczegóły procesu, synchronizacji i reguł wdrożenia: [Moduł T1 / MRN](docs/MODUL_NIETYPOWE_T1.md).
