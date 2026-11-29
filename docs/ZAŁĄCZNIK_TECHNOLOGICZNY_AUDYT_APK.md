# KapiKluska — załącznik technologiczny na podstawie audytu APK

## Źródło i zakres

Opracowanie sporządzono na podstawie dokumentu właściciela:
**„KapiKluska — audyt stanu obecnego | wersja PL + auto-fit”**, 31 stron, stan audytu 20.08.2026, analizowany artefakt: APK `Kapi1Apka19.08.apk`.

Audyt był analizą statyczną APK/DEX, zasobów i dostarczonego zrzutu ekranu. Nie był testem penetracyjnym backendu ani niezależnym testem runtime. Wnioski technologiczne należy traktować jako opis analizowanej wersji APK z daty audytu, a nie automatycznie jako inwentaryzację każdej późniejszej wersji.

## 1. Rozpoznany stos technologiczny

| Warstwa | Technologie / komponenty rozpoznane w APK |
|---|---|
| Aplikacja Android | Kotlin, Jetpack Compose, Material |
| Kamera | CameraX / Camera2 |
| Kody kreskowe | Google ML Kit Barcode Scanning |
| OCR | Google ML Kit Text Recognition + własny parser |
| AI / analiza obrazu | Gemini API / Gemini Vision |
| Backend / dane w chmurze | Firebase Cloud Firestore |
| Uwierzytelnianie | Firebase Authentication (e-mail/hasło, Google) |
| Dane lokalne | Room / SQLite oraz lokalne struktury stanu — według analizowanego APK |
| Sieć | OkHttp / Retrofit / Kotlin Serialization |
| Poczta | własna obsługa IMAP i parser MIME |
| Głos | Android SpeechRecognizer, Text-to-Speech, opcjonalnie OpenAI Speech |
| Obrazy | Coil |
| Logika aplikacyjna | AppViewModel, FirestoreRepository, AwbValidator |

## 2. Własne komponenty i logika biznesowa

Audyt wskazuje na trzy kluczowe elementy własne:
- **AppViewModel** — orkiestracja procesu skanowania, importu, użytkowników, synchronizacji, historii, raportów, audytu i diagnostyki.
- **FirestoreRepository** — odczyt i zapis przesyłek, statusów, historii, użytkowników i logów.
- **AwbValidator** — czyszczenie i walidacja AWB, rozpoznawanie przewoźnika, ocena kandydatów, ekstrakcja colli/wagi, normalizacja statusów i sektorów oraz obsługa duplikatów.

Wskazane w audycie metody i modele pokazują, że wartość rozwiązania tkwi w logice procesu, nie tylko w wykorzystaniu gotowych bibliotek.

## 3. Zidentyfikowane przepływy i funkcje

- CameraX → ML Kit → AwbValidator → AppViewModel → zapis i historia.
- Obsługa DHL/FedEx, walidacja AWB i kontrola duplikatów.
- Bufor przyjęcia / staging i akceptacja danych przed przejściem do dalszego procesu.
- Statusy OCZEKIWANIE / ZOSTAJE / WYDANE, sektory i historia.
- Import CSV/XLSX/TXT/JSON, wklejanie danych, OCR/AI i import poczty IMAP.
- Firebase Auth, Firestore, obecność użytkowników i strumienie danych.
- Raporty, eksport danych, logi audytowe, komendy głosowe, TTS i sygnały haptic.

## 4. Parametry artefaktu APK w chwili audytu

| Parametr | Wynik w raporcie |
|---|---:|
| Identyfikator aplikacji | `com.aistudio.kapikluska.kf5f` |
| Rozmiar APK | ok. 90 MB |
| Liczba plików DEX | 12 |
| Łączny rozmiar DEX | ok. 84,5 MB |
| Minimalne API wskazane w metadanych | 24 |
| Tryb kompilacji wskazany w metadanych D8 | debug |

To są dane historyczne z analizowanego pliku APK, nie deklaracja parametrów najnowszego wydania. Przed przekazaniem klientowi należy potwierdzić aktualny artefakt release.

## 5. Wnioski audytu — z zachowaniem daty i kontekstu

Raport ocenił analizowaną wersję:
- 8,1/10 jako produkt dla szerszego rynku,
- 9,0/10 za dopasowanie do konkretnego procesu magazynowego.

Najwyżej oceniono walidację AWB (9,1), bufor procesu (9,0), skanowanie (8,8), offline/chmurę (8,8), bazę/historię (8,7) i audyt (8,4). Najniższe obszary to bezpieczeństwo (6,5), gotowość komercyjna (6,8), skalowalność (7,0) i raportowanie (7,5).

Oceny są opinią autora raportu, a nie certyfikacją ani niezależnym benchmarkiem.

## 6. Ryzyka i działania przed wdrożeniem u klienta

Audyt wskazał potrzebę:
1. weryfikacji Firestore Security Rules i autoryzacji po stronie backendu,
2. formalnego RBAC (operator, lider, kierownik, audytor, administrator),
3. transakcyjnej ochrony krytycznych operacji i reguł konfliktów,
4. ograniczenia funkcji diagnostycznych i administracyjnych,
5. ochrony kluczy API, danych IMAP i eksportów,
6. wydania release build, podpisu i testów regresji,
7. potwierdzenia backupu i procedury odtwarzania,
8. rozwoju KPI operacyjnych.

**Ważne:** późniejsze testy właściciela potwierdzające działanie funkcji w realnej pracy należy dokumentować osobno. Nie unieważniają one automatycznie historycznych obserwacji statycznych, ale mogą aktualizować ocenę gotowości produktu. Z kolei stwierdzenia z audytu o brakach (np. panelu WWW lub funkcjach administracyjnych) trzeba zestawić z aktualną wersją aplikacji, ponieważ zakres mógł się zmienić po 20.08.2026.

## 7. Pozycjonowanie technologiczne do rozmów handlowych

KapiKluska powinna być przedstawiana jako **wyspecjalizowany, natywny system Android do obsługi przepływu przesyłek i pracy operatorów magazynowych**, łączący:
- mobilne skanowanie i walidację AWB,
- reguły DHL/FedEx i obsługę duplikatów,
- bufor przyjęcia, sektory i statusy,
- synchronizację danych,
- import/OCR/AI i pocztę IMAP,
- historię, audyt i raportowanie.

Nie należy przedstawiać jej jako pełnego systemu ERP ani enterprise WMS bez potwierdzenia odpowiedniego zakresu procesów, integracji i zabezpieczeń.

## 8. Zasada aktualizacji

Przy każdej nowej wersji APK należy aktualizować:
- numer wersji i datę builda,
- rozmiar APK i minSdk/targetSdk,
- listę zależności i usług zewnętrznych,
- wynik testów regresji,
- wynik testów bezpieczeństwa,
- status testu drukarki (jeśli jest oferowana),
- różnice względem audytu z 20.08.2026.

Nie wolno mieszać danych z różnych wersji APK bez oznaczenia daty i źródła.
