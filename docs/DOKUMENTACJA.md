# StockMate

Projekt zaliczeniowy z przedmiotu **Zaawansowane programowanie na platformę Android**.

## Cel i zakres

StockMate pomaga prowadzić mały magazyn. Użytkownik utrzymuje kartotekę produktów, rejestruje przyjęcia PZ i wydania WZ, wyszukuje towary po kodach i kontroluje zapasy na pulpicie. Raporty i eksport CSV pomagają sprawdzić ruch towaru oraz aktualną wartość stanów. Opcjonalne konto pozwala synchronizować magazyn między urządzeniami.

Aplikacja obsługuje całkowite ilości z jednostkami szt., kg, l i m. Ceny jednostkowe są zapisywane w groszach. Raporty sumują ilości w ramach jednej jednostki i liczą aktualną wartość produktu z bieżącej ceny i stanu. Historia PZ i WZ zapisuje ilości, jednostkę, nazwę produktu i czas. Historyczna wycena wymagałaby ceny z chwili operacji.

## Architektura

![Architektura MVVM](diagramy/architektura.svg)

Compose i Navigation Compose obsługują widoki oraz przejścia. ViewModel przyjmuje zdarzenia, udostępnia stan i uruchamia zadania w `viewModelScope`. Repozytorium odpowiada za operacje biznesowe i spójność danych. DAO wykonują zapytania Room, a obserwacje Flow aktualizują widoki. Formularze używają `rememberSaveable`, a ViewModel raportów przechowuje parametry trwającego eksportu w `SavedStateHandle`. Zakres obliczeń raportowych pracuje na `Dispatchers.Default`, a zapis CSV na `Dispatchers.IO`.

## Room i synchronizacja

![Encje Room](diagramy/room.svg)

Relacja historii do aktywnego produktu jest opcjonalna. `ON DELETE SET NULL` odłącza `liveProductId`, zachowując pierwotny identyfikator, nazwę i jednostkę produktu. Zmiana stanu i wpis PZ lub WZ są zapisywane w jednej transakcji. Migracje 1 → 2 → 3 → 4 rozszerzają bazę i zachowują dane.

Każde konto ma oddzielną bazę Room. W trybie konta zmiany są zapisywane w lokalnej kolejce. Firestore potwierdza je w transakcji z niezmiennym zdarzeniem i aktualizacją stanu. Stabilny identyfikator zdarzenia pozwala ponowić żądanie. Konflikt pozostaje do rozstrzygnięcia w ustawieniach. Reguły Firestore ograniczają dostęp do ścieżki właściciela. Szczegóły opisuje [FIREBASE.md](../FIREBASE.md).

## Przypadki użycia i ekrany

![Przypadki użycia](diagramy/przypadki-uzycia.svg)

1. Użytkownik dodaje produkt albo wyszukuje kod. Przy nieznanym kodzie skaner oferuje otwarcie formularza z wpisanym kodem.
2. W szczegółach wybiera PZ albo WZ, wpisuje ilość i opcjonalną notatkę. Aplikacja odrzuca wydanie przekraczające dostępny stan.
3. W historii filtruje PZ i WZ. W raportach wybiera okres, porównuje ruch i zapisuje CSV przez systemowy selektor plików.
4. Po zalogowaniu może włączyć synchronizację. Jawny import jest dostępny dla pustego magazynu w chmurze.

| Widok | Działanie |
| --- | --- |
| Pulpit | Stany, alerty, wycena i ostatnie ruchy |
| Produkty, formularz, szczegóły | CRUD, wyszukiwanie, filtry, PZ i WZ |
| Historia | Lista ruchów, filtry i szczegóły operacji |
| Skaner | Kamera i ręczne wprowadzanie kodu |
| Raporty | Okres, wykresy, eksport produktów i historii |
| Ustawienia i konto | Logowanie, rejestracja, reset hasła i status synchronizacji |

[Zrzuty wszystkich widoków](ZRZUTY.md).

## Biblioteki i środowisko

| Biblioteka | Przeznaczenie |
| --- | --- |
| Kotlin, Kotlin Coroutines i Flow | Logika, asynchroniczne zadania, reaktywne dane |
| Jetpack Compose, Material 3, Navigation Compose | Widoki, komponenty i nawigacja |
| Lifecycle ViewModel, Saved State | Stan ekranu i cykl życia |
| Room 2.8.4 i KSP | Lokalna baza SQLite, DAO i migracje |
| CameraX 1.4.2 i ML Kit Barcode Scanning 17.3.0 | Aparat i rozpoznawanie kodów na urządzeniu |
| Firebase Auth i Cloud Firestore, BoM 34.19.0 | Konto i synchronizacja |
| JUnit, Robolectric, Compose UI Test, AndroidJUnitRunner | Testy logiki, UI i integracji |

Android Studio z JDK zgodnym z konfiguracją Gradle, Android SDK 36 i Build Tools 36.0.0. Minimalna wersja Androida to API 23. Instalację i polecenia opisuje [README](../README.md). Zakres weryfikacji i wyniki opisują [testy](TESTY.md).
