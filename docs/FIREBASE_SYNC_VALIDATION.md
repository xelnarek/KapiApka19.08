# Weryfikacja synchronizacji Firebase

Przed scaleniem zmiana musi przejść dwa niezależne zestawy kontroli:

1. Android: `gradle testDebugUnitTest assembleDebug`. Testuje tożsamość jednej bazy Firestore, trwałą kolejkę i pozostałe testy jednostkowe.
2. Firebase Emulator: `node --test firestore.test.js storage.test.js` uruchomione przez `firebase emulators:exec --only firestore,storage`.

Scenariusz zdjęć GATE sprawdza upload JPEG przez anonimową sesję Firebase na urządzeniu A, a następnie pobranie tego samego pliku przez inną sesję urządzenia B. Osobne przypadki sprawdzają odmowę dostępu bez sesji oraz odmowę niewłaściwego rozszerzenia i MIME type. Test T1/MRN rejestruje listener drugiego użytkownika przed zapisem pierwszego i sprawdza dostarczenie aktualizacji w czasie rzeczywistym.

Czerwone uruchomienie z commitów sprzed naprawy testu nie jest wynikiem walidacji aktualnego commitu. Należy oceniać run przypięty do aktualnego SHA gałęzi PR.

## Publikacja reguł w rzeczywistym projekcie Firebase

Testy emulatora nie publikują reguł w chmurze. Produkcyjny workflow znajduje się w GitHub Actions:

1. Dodaj sekret repozytorium lub środowiska `FIREBASE_SERVICE_ACCOUNT_JSON` z pełną treścią JSON konta usługi.
2. Konto usługi musi mieć uprawnienia do tworzenia i odczytu rulesets/releases Firestore oraz wdrażania Storage Rules w projekcie `kapi-kluska`.
3. Otwórz Actions → Deploy Firebase Security Rules → Run workflow i wpisz dokładnie `DEPLOY`.

Workflow sprawdza, czy `firebase.json` wskazuje dokładnie jedną oczekiwaną bazę `ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8`, wdraża tę bazę przez `firestore:<databaseId>` wraz z Storage, a następnie pobiera aktywny release Firebase Rules API i porównuje zawartość aktywnego rulesetu bajt po bajcie z `firestore.rules`. Job kończy się powodzeniem dopiero po przejściu tego sprawdzenia.

Ręczne polecenie równoważne dla Firestore:
```bash
firebase deploy --only firestore:ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8 --project kapi-kluska
```

Dla samego Storage:
```bash
firebase deploy --only storage --project kapi-kluska
```

Wdrażanie nadpisuje reguły ustawione obecnie w konsoli. Przed deployem należy sprawdzić, czy pliki repozytorium zawierają cały oczekiwany zestaw reguł. Nie używać reguł publicznych `allow read, write: if true`.

Po wdrożeniu:
- sprawdź aktywny release dla nazwanej bazy oraz zawartość reguł;
- sprawdź Storage Rules dla bucketu `kapi-kluska.firebasestorage.app`;
- odczekaj na propagację reguł, która może potrwać kilka minut;
- zaloguj dwóch różnych użytkowników Google na dwóch urządzeniach;
- dodaj i zmień rekord T1/MRN, PACZKI oraz GATE na urządzeniu A i potwierdź odczyt na B; powtórz w kierunku B → A;
- odłącz Internet, wykonaj zmianę, zamknij i uruchom aplikację ponownie, przywróć Internet i potwierdź opróżnienie kolejki bez duplikatów.

Nie należy uruchamiać polecenia z konta bez uprawnień do wdrażania reguł.
