# StockMate — konta i synchronizacja

## Konfiguracja usługi

1. W [Firebase Console](https://console.firebase.google.com/) otwórz projekt albo utwórz nowy w planie Spark. W **Ustawienia projektu → Twoje aplikacje** dodaj aplikację Android z nazwą pakietu `pl.stockmate`.
2. Pobierz konfigurację tej aplikacji do `C:\Projects\StockMate\app\google-services.json`. Plik jest ignorowany przez Git. Gradle odczytuje wpis dla `pl.stockmate` i generuje zasoby potrzebne SDK. Do uruchomienia trybu lokalnego plik jest opcjonalny. Klucze kont usług nie są potrzebne.
3. W **Authentication → Sign-in method** włącz **Email/Password**. W **Authentication → Templates** można dostosować wiadomość resetowania hasła. Aplikacja wybiera język urządzenia.
4. W **Firestore Database** utwórz domyślną bazę Cloud Firestore w trybie natywnym i produkcyjnym, w wybranym regionie. Na karcie **Rules** wklej zawartość `firestore.rules` i wybierz **Publish**. Reguły domyślnie odmawiają dostępu. Indeks pojedynczego pola `sequence` obsługuje odczyt zdarzeń.
5. W Android Studio wykonaj **Sync Project with Gradle Files** i zbuduj zwykły Debug. W aplikacji otwórz **Ustawienia → Konto i synchronizacja**. Po rejestracji lub zalogowaniu użyj **Włącz synchronizację**. Na pustym koncie możesz zamiast tego jawnie potwierdzić import lokalnego magazynu.

## Dane i synchronizacja

Room jest źródłem danych ekranów. Migracja 3 → 4 dodaje kolejkę, potwierdzoną projekcję i kursor synchronizacji. Plik `stockmate.db` zachowuje magazyn gościa. Każdy użytkownik ma oddzielną bazę Room identyfikowaną skrótem UID. Wylogowanie przywraca widok magazynu gościa. Dane konta pozostają na urządzeniu i są dostępne po ponownym zalogowaniu na to konto.

| Ścieżka w koncie `users/{uid}` | Zawartość |
| --- | --- |
| `warehouse/state` | Kolejność potwierdzonych zmian i identyfikator najnowszej zmiany |
| `events/{eventId}` | Niezmienne zdarzenia, w tym PZ/WZ, archiwizacja i import |
| `products/p{productId}` | Aktualny produkt albo znacznik archiwizacji |
| `codes/{sha256}` | Rezerwacja kodu produktu podczas tworzenia lub edycji |

Każda zmiana konta trafia do trwałej kolejki Room w tej samej transakcji, w której aplikacja aktualizuje magazyn. Po włączeniu synchronizacji aplikacja reaguje na kolejkę, powrót internetu i zmiany dokumentu stanu. Żądania można też wznowić ręcznie w ustawieniach. Po zamknięciu procesu kolejka pozostaje w Room i jest wznawiana po ponownym uruchomieniu. Aplikacja nie planuje synchronizacji w uśpionym procesie przez WorkManager.

Firestore atomowo zapisuje zdarzenie, stan magazynu, znacznik kolejności i ewentualną zmianę rezerwacji kodu. Transakcja sprawdza, czy zdarzenie o tym samym UUID zostało już zapisane, i przelicza PZ/WZ względem bieżącego stanu. Pobieranie odbywa się przyrostowo według `sequence` w porcjach do 100 zdarzeń. Reguły wymagają właściciela i wspólnego zapisu dokumentów. Dla zwykłych ruchów kontrolują ilości przed i po, jednostkę i zgodność z projekcją. Ręczne modyfikacje dokumentów, resetowanie kursora lub usuwanie pojedynczych zdarzeń przez administratora przerwą spójność historii.

## Import i konflikty

Import kopiuje magazyn gościa z jego historią dopiero po potwierdzeniu. Wymaga pustego magazynu konta w Room i w Firestore. Jedna transakcja zachowuje powiązania i pozwala bezpiecznie ponowić zapis po utracie połączenia. Ograniczenia jednego importu to 100 aktywnych produktów, 2000 wpisów historii i 450 kB danych. Po przekroczeniu limitu kopia pozostaje w magazynie gościa. Nie ma automatycznego scalania niepustych magazynów.

Wydanie offline jest tymczasowe do zatwierdzenia przez Firestore. Jeśli drugi klient zmniejszy dostępny stan, aplikacja przywraca stan zatwierdzony, zachowuje zamiar w kolejce konfliktów i wskazuje przyczynę. W ustawieniach można ponowić zmianę względem bieżącego stanu albo ją odrzucić. Ponowienie konfliktowej edycji może zastosować lokalną wersję danych produktu po potwierdzeniu przez użytkownika. Zatwierdzone zdarzenia pozostają w historii.

## Testy

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest
```

Testy integracji usług wymagają Firebase CLI, Javy oraz Node.js z wbudowanym `fetch`. Uruchom je na lokalnych emulatorach z fikcyjnym projektem:

```powershell
firebase emulators:exec --project demo-stockmate --only auth,firestore "node --test tests/firebase.test.mjs"
```

Do ręcznych testów Androida uruchom `firebase emulators:start --project demo-stockmate --only auth,firestore` i zbuduj Debug z `-PstockmateFirebaseEmulator=true`. Na standardowym emulatorze Androida aplikacja użyje hosta `10.0.2.2` i portów 9099 oraz 8080. W tej konfiguracji używaj wyłącznie fikcyjnych adresów i testowych danych. Link resetowania hasła do ręcznego testu pojawia się w konsoli emulatora Auth. Wersja testowa ma oddzielny identyfikator aplikacji `pl.stockmate.firebase.test` i oddzielne dane lokalne. Wersja produkcyjna ignoruje przełącznik testowy.

Warianty z `-PstockmateFirebaseEmulator=true` albo `-PstockmateLocalOnly=true` pomijają rzeczywisty plik `app/google-services.json`. Pierwszy służy do lokalnych testów kont i synchronizacji, drugi do demonstracji magazynu Room.
