# Weryfikacja synchronizacji Firebase

Przed scaleniem zmiana musi przejść dwa niezależne zestawy kontroli:

1. Android: `gradle testDebugUnitTest assembleDebug`. Testuje tożsamość jednej bazy Firestore, trwałą kolejkę i pozostałe testy jednostkowe.
2. Firebase Emulator: `node --test firestore.test.js storage.test.js` uruchomione przez `firebase emulators:exec --only firestore,storage`.

Scenariusz zdjęć GATE sprawdza upload JPEG przez anonimową sesję Firebase na urządzeniu A, a następnie pobranie tego samego pliku przez inną sesję urządzenia B. Osobne przypadki sprawdzają odmowę dostępu bez sesji oraz odmowę niewłaściwego rozszerzenia i MIME type.

Czerwone uruchomienie z commitów sprzed naprawy testu nie jest wynikiem walidacji aktualnego commitu. Należy oceniać run przypięty do aktualnego SHA gałęzi PR.

## Publikacja reguł w rzeczywistym projekcie Firebase

Testy emulatora nie publikują reguł w chmurze. Po zatwierdzeniu zmian osoba z uprawnieniami do wdrażania reguł w projekcie `kapi-kluska` powinna wykonać z katalogu głównego repozytorium:

```bash
firebase login
firebase deploy --only firestore,storage --project kapi-kluska
```

Konfiguracja `firebase.json` wskazuje nazwaną bazę Firestore `ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8` oraz plik `storage.rules`. Polecenie publikuje reguły dla wszystkich baz Firestore skonfigurowanych w pliku oraz reguły Storage. Wdrażanie nadpisuje reguły ustawione obecnie w konsoli, dlatego przed wykonaniem trzeba sprawdzić, czy pliki repozytorium zawierają cały oczekiwany zestaw reguł.

Po wdrożeniu należy sprawdzić w Firebase Console:
- wybraną bazę o powyższym identyfikatorze i aktywną wersję Firestore Rules;
- Storage Rules dla bucketu `kapi-kluska.firebasestorage.app`;
- czy dwie zalogowane kopie aplikacji widzą wzajemnie nowe rekordy i zdjęcia GATE.

Nie należy uruchamiać polecenia z konta bez uprawnień do wdrażania reguł.