# StockMate

Lokalny magazyn na Androida od wersji 6.0 (API 23). W zakładce **Produkty** można dodawać, przeglądać, edytować i usuwać produkty. Lista pozwala szukać po nazwie i kodzie, filtrować po kategorii i zmieniać kolejność sortowania. Pulpit pokazuje sumy osobno dla każdej jednostki oraz liczbę produktów poniżej minimum.

## Uruchomienie

Otwórz katalog główny w Android Studio, wybierz dołączony do IDE JDK jako Gradle JDK i zsynchronizuj projekt. SDK Manager powinien mieć zainstalowane Android SDK Platform 36, Build Tools 36.0.0 i Platform Tools. Wybierz konfigurację modułu `app` oraz urządzenie lub emulator z API 23 lub wyższym i użyj **Run**.

W terminalu Windows ustaw `JAVA_HOME` na JDK, a `ANDROID_HOME` na katalog SDK albo podaj ścieżkę SDK w `local.properties`. Na tej maszynie katalog profilu zawiera polski znak. Dla procesów testowych ustaw katalog pamięci Gradle w projekcie:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:GRADLE_USER_HOME = "$PWD\.gradle\user-home"
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lintDebug
```

Pierwsza kompilacja i pierwsze testy pobierają zależności z sieci. Plik APK powstaje w `app/build/outputs/apk/debug/app-debug.apk`.

## Struktura

- `ui` zawiera ekrany Compose, motyw Material 3, graf Navigation Compose i `InventoryViewModel`. Ekrany obserwują stan zgodnie z cyklem życia Androida.
- `domain` waliduje nazwę, nieujemne całkowite ilości i ceny PLN z maksymalnie dwoma miejscami po przecinku. Ceny są zapisywane jako całkowita liczba groszy.
- `data` zawiera encję produktu, DAO, bazę Room oraz repozytorium. DAO udostępnia listę przez Flow i zapisuje produkty za pomocą funkcji zawieszającej. Schemat bazy jest eksportowany do `app/schemas`.
- `StockMateApplication` tworzy repozytorium współdzielone przez aplikację. Dane są przechowywane w prywatnej bazie urządzenia.

## Testy

Testy JUnit weryfikują walidację ilości i cen. Testy Robolectric obejmują migrację oraz zapis, edycję, wyszukiwanie i usuwanie produktu. Uruchamiają się na JVM z Androidem API 35.

## Dane magazynu

Migracja Room z wersji 1 do 2 zachowuje identyfikatory, nazwy, ilości i daty utworzenia. Dla dotychczasowych produktów ustawia jednostkę `szt.`, kategorię **Bez kategorii**, cenę i minimum równe 0 oraz datę modyfikacji równą dacie utworzenia. Kod i opis pozostają puste.

Kod kreskowy lub QR wpisuje się w formularzu. Niepuste kody mają unikalność w bazie. Ilość i minimum są liczbami całkowitymi w wybranej jednostce. Produkt jest oznaczony jako poniżej minimum wtedy, gdy ma ustawione dodatnie minimum, a jego ilość jest mniejsza lub równa temu progowi. Zakładka **Historia** pokazuje przyjęcia PZ i wydania WZ.

## Operacje magazynowe

Szczegóły produktu udostępniają przyjęcie PZ, wydanie WZ i przejście do historii z filtrem tego produktu. Ruch ma dodatnią ilość całkowitą i opcjonalną notatkę. Stan istniejącego produktu zmienia się przez ruch magazynowy. Dodatni stan wpisany przy tworzeniu nowego produktu jest rejestrowany jako PZ z notatką o stanie początkowym.

Migracja Room z wersji 2 do 3 dodaje tabelę operacji i indeksy wyszukiwania. Dotychczasowe salda są zachowane bez tworzenia wpisów w historii. Baza w wersji 1 przechodzi kolejno obie migracje. Ruch aktualizuje stan i zapisuje wpis w jednej transakcji, a wydanie ponad dostępny stan jest odrzucane. Wpis zawiera kopię nazwy i jednostki z chwili operacji, dzięki czemu pozostaje czytelny po zmianie nazwy albo usunięciu produktu. Jednostkę wybiera się podczas tworzenia produktu.

Historia pobiera operacje partiami po 50 z Room i filtruje je w SQL według typu i produktu. Rekordy z tym samym czasem są porządkowane według identyfikatora. Testy obejmują pusty i częściowy stan, przepełnienie, wycofanie transakcji, równoległe zapisy, ponowne otwarcie bazy, zachowanie historii po usunięciu produktu oraz odtworzenie aktywności podczas pracy z formularzem.

## Skanowanie kodów

Przycisk **Skanuj kod** na Pulpicie i w Produktach otwiera skaner. Znany kod prowadzi do szczegółów produktu, a nieznany pozwala otworzyć formularz z uzupełnionym kodem. Przycisk **Skanuj kod do formularza** uzupełnia pole kodu i zachowuje pozostałe wartości. Produkt zapisuje się po wybraniu **Zapisz**.

CameraX 1.4.2 obsługuje podgląd i cykl życia aparatu. ML Kit Barcode Scanning 17.3.0 ma model umieszczony w aplikacji. Obsługiwane formaty to EAN-13, EAN-8, UPC-A, UPC-E, Code 128, Code 39 i QR. Ręczne wpisanie kodu działa również bez uprawnienia do aparatu. Kody mają do 512 znaków, zachowują wielkość liter i zera wiodące. Zawartość QR trafia do wyszukiwania jako tekst. Etap nie wymaga zmiany schematu Room.

## Raporty i eksport CSV

Pulpit pokazuje aktualne stany w podziale na jednostki, wartość zapasów, alerty, liczniki operacji dla wybranego okresu i pięć ostatnich ruchów. Niski stan oznacza ilość równą lub niższą od dodatniego minimum. Widok produktów i pulpit stosują tę samą definicję.

Karta **Raporty** pozwala wybrać ostatnie 7 lub 30 dni, bieżący miesiąc albo własny zakres. Daty wpisuje się w formacie RRRR-MM-DD. Raport obejmuje obie daty w lokalnej strefie urządzenia. Wykres aktywności przedstawia liczbę ruchów w dniach z wpisami, a dla zakresów powyżej około dwóch miesięcy grupuje je miesięcznie. Wydania są porównywane osobno dla każdej jednostki. Wartość magazynu i rankingi wartości korzystają z aktualnych stanów i cen. Aplikacja nie przechowuje historycznej ceny operacji.

**Eksport produktów** zapisuje bieżący katalog. **Eksport historii** uwzględnia wybrany zakres wraz z operacjami usuniętych produktów. Systemowe okno pozwala wskazać miejsce zapisu, a po udanym eksporcie można udostępnić dokument. Pliki mają kodowanie UTF-8 z BOM, separator średnik, przecinek dziesiętny i daty z przesunięciem strefy czasowej. W arkuszu warto importować kolumnę Kod jako tekst, aby zachować zera wiodące. Tekst mogący uruchomić formułę otrzymuje w CSV poprzedzający apostrof.

## Konta i synchronizacja

StockMate działa lokalnie bez konta. Ustawienia kont wymagają konfiguracji Firebase. Instrukcja konfiguracji, testów i obsługi konfliktów jest w [FIREBASE.md](FIREBASE.md).
