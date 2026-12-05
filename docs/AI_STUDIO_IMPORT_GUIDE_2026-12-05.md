# KapiKluska — bezpieczny import do Google AI Studio

Data przygotowania: 2026-12-05

## Źródło importu

- Repozytorium: https://github.com/xelnarek/KapiApka19.08
- Gałąź importowa: `ai-studio/import-ready-2026-12-05`
- Kod bazowy: commit `3ab56e57e5b6d4b9613ac4c644e047bb7e612752` (PR #39)
- Gałąź jest kopią kontrolowanego punktu przywrócenia; nie jest to potwierdzenie wdrożenia do AI Studio ani produkcji.

## Polecenie dla agenta AI Studio

Zaimportuj cały projekt bez generowania go od nowa. Najpierw wykonaj audyt struktury i zależności, następnie pokaż listę wykrytych problemów. Nie wykonuj masowej migracji ani automatycznego zastępowania plików. Repozytorium GitHub i wskazana gałąź są źródłem prawdy dla tej kopii projektu.

Nie usuwaj, nie upraszczaj i nie zastępuj atrapami (stub/no-op) istniejących implementacji:
- modułów Android Kotlin/Jetpack Compose i konfiguracji Gradle,
- PACZKI, T1/MRN i GATE,
- Room, SQLite, transactional outbox, retry i listenerów Firestore,
- FirebaseAppBootstrap, konfiguracji nazwanej bazy Firestore i Firebase Storage,
- walidacji, testów, manifestu, zasobów i dokumentacji.

Nie zmieniaj bez osobnej, zweryfikowanej poprawki:
- applicationId/package name `com.aistudio.kapikluska.kf5f`,
- Firebase Project ID `kapi-kluska`,
- identyfikatora nazwanej bazy Firestore, bucketu Storage ani schematów kolekcji,
- reguł Firestore/Storage, uwierzytelniania, podpisywania APK ani lokalnych kolejek,
- istniejących adresów produkcyjnych i konfiguracji domeny.

Przed każdą zmianą wieloplikową przedstaw diff i uzasadnienie. Nie nadpisuj istniejących plików poprawkami wygenerowanymi od nowa. Nie publikuj zmian do produkcyjnego Firebase, Cloud Run, GitHub Pages ani domeny bez osobnej weryfikacji celu i planu wycofania.

## Sekrety i dane

Nie dodawaj do repozytorium ani ZIP-a sekretów: kluczy API, service-account JSON, prywatnego keystore, haseł, tokenów, danych operatorów, zdjęć ani danych przesyłek. Używaj panelu Secrets / GitHub Actions Secrets. Nie wypisuj wartości sekretów w logach ani kodzie klienta.

## Bieżący wynik walidacji

Commit bazowy `3ab56e5` ma zakończone powodzeniem:
- Android unit tests,
- Android Lint,
- assembleDebug,
- testy reguł Firestore i Storage na emulatorach.

Run CI: https://github.com/xelnarek/KapiApka19.08/actions/runs/47508847362

Uwaga krytyczna: w tym runie sekret `KAPI_DEBUG_KEYSTORE_BASE64` nie był skonfigurowany. APK otrzymał tymczasowy podpis runnera, którego SHA-1 (`ac815aa5447d782ee1bb6cc51a56c5ca901fe5e3`) nie pasuje do SHA-1 zarejestrowanych w Firebase. Artefakt jest więc wyłącznie testowy; Google Sign-In i aktualizacja istniejącej instalacji nie są potwierdzone. Nie używaj go jako wydania produkcyjnego.

Run CI nie wdrażał reguł ani danych do produkcyjnego Firebase.

## Testy nadal wymagane przed wydaniem

1. Odzyskać oryginalny keystore i potwierdzić zgodność SHA-1 z Firebase.
2. Przetestować Google Sign-In na telefonie.
3. Przeprowadzić synchronizację między dwiema fizycznymi instalacjami, również po utracie sieci i restarcie procesu.
4. Przetestować rzeczywisty wydruk na Zebra ZM600.
5. Oddzielnie zaplanować WorkManager dla trwałego wznowienia kolejki PACZKI oraz serwerową atomową rezerwację tablic GATE dla wielu urządzeń.

## Zasada publikacji

Samo zaimportowanie kodu do AI Studio nie oznacza wdrożenia aplikacji, APK, reguł Firebase ani domeny. Po imporcie najpierw porównaj listę plików z tą gałęzią, uruchom preview/build i pokaż różnice. Zachowaj istniejący adres i produkcyjne zasoby bez zmian do czasu testów akceptacyjnych.
