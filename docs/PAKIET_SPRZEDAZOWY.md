# KapiKluska — pakiet przygotowania do sprzedaży

Dokument roboczy. Ceny i warunki poniżej są propozycją do walidacji z klientami, a nie zatwierdzonym cennikiem.

## 0. Podstawa techniczna

Szczegółowy wykaz stosu technologicznego i architektury znajduje się w [załączniku technologicznym opartym na audycie APK z 20.08.2026](ZAŁĄCZNIK_TECHNOLOGICZNY_AUDYT_APK.md). Raport dotyczy konkretnego artefaktu APK i analizy statycznej; w ofercie należy rozdzielać ustalenia historyczne od funkcji potwierdzonych w aktualnej wersji operacyjnej.

## 1. Pozycjonowanie

**KapiKluska — mobilny system obsługi operacji magazynowych i przesyłek.**

Główna obietnica wartości:
- praca zespołu na wspólnych danych,
- praca online i offline,
- automatyczna synchronizacja po odzyskaniu sieci,
- szybsze wprowadzanie danych dzięki importowi, OCR i skanowaniu,
- kontrola przesyłek, historii i raportów w aplikacji mobilnej oraz panelu WWW.

Nie pozycjonować produktu jako pełnego systemu ERP ani uniwersalnego WMS, dopóki zakres integracji i procesów nie zostanie potwierdzony u klientów.

## 2. Funkcje potwierdzone przez właściciela w testach operacyjnych

- import danych,
- OCR i skanowanie,
- synchronizacja między użytkownikami i aktualizacje w czasie rzeczywistym,
- tryb online/offline i automatyczna synchronizacja po powrocie sieci,
- panel WWW,
- raporty, historia i lista trackingowa,
- komendy głosowe,
- walidacje i blokady duplikatów,
- backupy automatyczne oraz import/eksport,
- zarządzanie użytkownikami i panel administratora,
- test obciążeniowy przechodzący w środowisku właściciela.

## 3. Funkcje / obszary wymagające potwierdzenia przed ofertą

1. Drukarka Zebra ZM600 — wykonać test na fizycznym urządzeniu, sprawdzić format, komunikację, ponowienie po błędzie i czytelność etykiety.
2. Bezpieczeństwo produkcyjne — niezależnie zweryfikować reguły Firebase, role po stronie backendu, dostęp do panelu WWW i lokalnego serwera.
3. Separacja klientów — ustalić, czy każdy klient otrzyma osobny projekt/bazę, czy dane będą logicznie rozdzielone w jednej usłudze.
4. Odzyskiwanie danych — wykonać próbne odtworzenie backupu, nie tylko potwierdzić jego tworzenie.
5. Konflikty edycji — sprawdzić równoczesną edycję tego samego rekordu przez dwóch użytkowników.
6. Zgodność prawna — określić role administratora i podmiotu przetwarzającego dane oraz przygotować dokumenty RODO, jeśli produkt będzie przetwarzał dane osobowe.

## 4. Proponowany model komercyjny do testów

Nie publikować cen jako ostatecznych przed rozmowami z 5–10 potencjalnymi klientami.

| Oferta testowa | Proponowana cena |
|---|---:|
| Starter — mały zespół | 149 zł / miesiąc |
| Standard — zespół do 5 użytkowników | 299 zł / miesiąc |
| Pro — zespół do 10 użytkowników | 499 zł / miesiąc |
| Wdrożenie i konfiguracja | 500–2 000 zł jednorazowo |
| Większy magazyn / integracje | wycena indywidualna |

Do każdej oferty doprecyzować: limit użytkowników, liczbę stanowisk, limity danych, koszt infrastruktury, wsparcie, aktualizacje, SLA, okres wypowiedzenia, VAT i koszty urządzeń.

## 5. Najbezpieczniejsza oferta na start

**Płatny pilotaż 30 dni** w jednym magazynie:
- konfiguracja środowiska,
- utworzenie kont użytkowników,
- import próbnej lub uzgodnionej bazy danych,
- szkolenie,
- test scenariuszy operacyjnych,
- raport z wyników i decyzja o abonamencie.

Pilotaż powinien mieć pisemny zakres, kryteria akceptacji, zasady dostępu do danych i procedurę zakończenia.

## 6. Krótki opis do pierwszego kontaktu

Dzień dobry,

rozwijam KapiKluska — mobilny system wspierający obsługę przesyłek i operacje magazynowe. Aplikacja łączy import i OCR, tracking, historię, raporty, panel WWW oraz synchronizację zespołu. Może pracować również bez połączenia z internetem, a po jego odzyskaniu automatycznie synchronizuje dane.

Szukam 2–3 firm, które chciałyby przetestować rozwiązanie w kontrolowanym, płatnym pilotażu. Mogę pokazać działanie aplikacji na krótkiej prezentacji i sprawdzić dopasowanie do Państwa procesu.

Czy możemy umówić 20-minutową demonstrację?

## 7. Pytania kwalifikujące potencjalnego klienta

- Ile przesyłek / rekordów obsługuje magazyn dziennie?
- Ilu pracowników i urządzeń będzie korzystać z systemu?
- Jak obecnie odbywa się import, skanowanie, tracking i raportowanie?
- Czy magazyn ma miejsca z niestabilnym internetem?
- Jakie drukarki i etykiety są używane?
- Czy potrzebne są integracje z kurierami, ERP lub systemami klienta?
- Kto podejmuje decyzję zakupową i jaki jest budżet?

## 8. Materiały wymagane do publikacji oferty

- film demonstracyjny 60–90 sekund,
- 6–8 zrzutów ekranu bez danych rzeczywistych,
- instrukcja PDF,
- cennik i zakres licencji,
- warunki pilotażu,
- dane kontaktowe,
- polityka prywatności i dokumentacja przetwarzania danych,
- lista wymagań technicznych i obsługiwanych urządzeń.

## 9. Zasady negocjacji

- Nie obiecywać funkcji, których nie przetestowano u klienta.
- Nie sprzedawać dostępu do produkcyjnego środowiska właściciela jako środowiska klienta.
- Nie przekazywać kluczy API ani kont administracyjnych.
- Nie przekazywać praw autorskich bez odrębnej umowy i wyceny.
- Oddzielić cenę licencji, wdrożenia, integracji i wsparcia.
- Przed demonstracją używać danych demonstracyjnych lub zanonimizowanych.
