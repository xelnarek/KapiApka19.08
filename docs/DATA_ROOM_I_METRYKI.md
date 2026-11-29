# KapiKluska — data room, metryki i przygotowanie do due diligence

Dokument roboczy dla właściciela. Nie publikować publicznie. Wypełniać wyłącznie prawdziwymi danymi; nie wpisywać danych klientów ani sekretów do repozytorium.

## 1. Dane biznesowe — aktualizowane co miesiąc

| Wskaźnik | Wartość | Okres / źródło |
|---|---|---|
| Płacący klienci | Do uzupełnienia | |
| Aktywne magazyny / lokalizacje | Do uzupełnienia | |
| Aktywni użytkownicy miesięcznie | Do uzupełnienia | |
| MRR — miesięczny przychód powtarzalny | Do uzupełnienia | |
| ARR — MRR × 12 | Do wyliczenia | |
| Przychód z wdrożeń | Do uzupełnienia | |
| Koszty infrastruktury i usług AI/OCR | Do uzupełnienia | |
| Koszty wsparcia i utrzymania | Do uzupełnienia | |
| Marża brutto | Do wyliczenia | |
| Rezygnacje klientów (logo churn) | Do uzupełnienia | |
| Utrata MRR (revenue churn) | Do uzupełnienia | |
| Średni czas wdrożenia | Do uzupełnienia | |
| Zgłoszenia wsparcia na klienta | Do uzupełnienia | |
| Liczba incydentów / awarii | Do uzupełnienia | |

Nie podawać ARR jako przychodu osiągniętego, jeśli jest to jedynie prognoza. Oddzielić przychód faktyczny, zakontraktowany i prognozowany.

## 2. Dokumenty do bezpiecznego data room

### Produkt i technologia
- [Załącznik technologiczny na podstawie audytu APK z 20.08.2026](ZAŁĄCZNIK_TECHNOLOGICZNY_AUDYT_APK.md) — stack, architektura, komponenty własne, ograniczenia i lista działań przed wdrożeniem.
- diagram architektury aplikacji, panelu WWW i usług backendowych,
- instrukcja instalacji i konfiguracji,
- instrukcja administratora i użytkownika,
- procedura backupu i udokumentowany test odtworzenia,
- opis synchronizacji online/offline i obsługi konfliktów,
- lista obsługiwanych urządzeń i przetestowanych drukarek,
- historia wydań, znane ograniczenia i plan rozwoju,
- procedura budowania APK i wydania nowej wersji.

### Własność intelektualna
- wykaz autorów i wkładów w kod,
- umowy przeniesienia praw od wykonawców, jeśli występują,
- lista bibliotek i licencji open source,
- prawa do nazwy, logo, grafik i domen,
- wykaz zewnętrznych usług i warunków ich przeniesienia,
- potwierdzenie, które konta i zasoby należą do sprzedającego.

### Finanse i sprzedaż
- umowy abonamentowe i pilotażowe po anonimizacji,
- faktury i potwierdzenia wpływów,
- zestawienie MRR, ARR, churn i marży,
- koszty hostingu, Firebase, OCR, API, wsparcia i urządzeń,
- pipeline sprzedaży z etapami, bez ujawniania zbędnych danych osobowych.

### Bezpieczeństwo i prywatność
- opis danych przetwarzanych przez system,
- role administratora i podmiotu przetwarzającego,
- zasady retencji i usuwania danych,
- reguły dostępu i wyniki audytu,
- procedura reagowania na incydent,
- umowy powierzenia i polityka prywatności, jeśli wymagane.

## 3. Czego nie umieszczać w data room bez kontroli

- haseł, tokenów, kluczy API, prywatnych kluczy i plików produkcyjnych,
- pełnych eksportów zawierających dane osobowe lub tracking klientów,
- danych logowania do kont prywatnych,
- kopii baz produkcyjnych bez anonimizacji i podstawy prawnej,
- dostępu administratora do środowiska produkcyjnego.

Dostęp do data room udzielać po weryfikacji zainteresowanego nabywcy, najlepiej po NDA. Stosować dostęp tylko do odczytu, indywidualne konta i rejestr dostępu.

## 4. Testy przed rozmowami z nabywcą

- [ ] Fizyczny wydruk Zebra ZM600 i zapis wyniku.
- [ ] Test odtworzenia backupu w odrębnym środowisku.
- [ ] Test równoczesnej edycji tego samego rekordu.
- [ ] Test reguł Firebase i uprawnień z konta zwykłego użytkownika.
- [ ] Test dostępu do panelu WWW i lokalnego serwera.
- [ ] Test separacji danych między dwoma środowiskami klientów.
- [ ] Powtarzalny build APK z czystego środowiska.
- [ ] Sprawdzenie zależności, licencji i sekretów w repozytorium.
- [ ] Spis kosztów miesięcznych utrzymania jednego klienta.

## 5. Poufny teaser dla nabywcy — uzupełnić po zdobyciu danych

**Projekt:** KapiKluska  
**Kategoria:** mobilne oprogramowanie do obsługi operacji magazynowych i przesyłek  
**Model:** abonament/licencja, wdrożenia oraz możliwość nabycia produktu  
**Status:** produkt używany operacyjnie przez właściciela; zakres funkcji i poziom weryfikacji opisane w dokumentacji  
**Klienci płacący:** do uzupełnienia  
**MRR / ARR:** do uzupełnienia  
**Marża brutto:** do uzupełnienia  
**Koszt wdrożenia klienta:** do uzupełnienia  
**Zakres transakcji:** do negocjacji — licencja, dystrybucja, wyłączność lub nabycie aktywów/IP  
**Powód rozmów:** poszukiwanie partnera strategicznego lub nabywcy dla dalszego skalowania

Nie publikować teaseru z pustymi polami jako oferty sprzedaży. Najpierw uzupełnić potwierdzone dane.
