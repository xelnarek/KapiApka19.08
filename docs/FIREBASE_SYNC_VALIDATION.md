# Weryfikacja synchronizacji Firebase

Przed scaleniem zmiana musi przejść dwa niezależne zestawy kontroli:

1. Android: `gradle testDebugUnitTest assembleDebug`. Testuje tożsamość jednej bazy Firestore, trwałą kolejkę i pozostałe testy jednostkowe.
2. Firebase Emulator: `node --test firestore.test.js storage.test.js` uruchomione przez `firebase emulators:exec --only firestore,storage`.

Scenariusz zdjęć GATE sprawdza upload JPEG przez anonimową sesję Firebase na urządzeniu A, a następnie pobranie tego samego pliku przez inną sesję urządzenia B. Osobne przypadki sprawdzają odmowę dostępu bez sesji oraz odmowę niewłaściwego rozszerzenia i MIME type.

Czerwone uruchomienie z commitów sprzed naprawy testu nie jest wynikiem walidacji aktualnego commitu. Należy oceniać run przypięty do aktualnego SHA gałęzi PR.