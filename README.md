# StockMate

Lokalny magazyn na Androida od wersji 6.0 (API 23). W zakładce **Produkty** można dodać nazwę produktu i początkową liczbę sztuk. Pulpit sumuje stany, Historia pokazuje dodane produkty od najnowszego, a Ustawienia wyświetlają informacje o aplikacji i motywie systemowym.

## Uruchomienie

Otwórz katalog główny w Android Studio, wybierz dołączony do IDE JDK jako Gradle JDK i zsynchronizuj projekt. SDK Manager powinien mieć zainstalowane Android SDK Platform 36, Build Tools 36.0.0 i Platform Tools. Wybierz konfigurację modułu `app` oraz urządzenie lub emulator z API 23 lub wyższym i użyj **Run**.

W terminalu Windows ustaw `JAVA_HOME` na JDK (projekt korzysta z Gradle 9.3.1), a `ANDROID_HOME` na katalog SDK albo podaj ścieżkę SDK w `local.properties`. Na tej maszynie katalog profilu zawiera polski znak. Dla procesów testowych ustaw katalog pamięci Gradle w projekcie:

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
- `domain` sprawdza nazwę produktu i dopuszcza całkowitą, nieujemną liczbę sztuk.
- `data` zawiera encję produktu, DAO, bazę Room oraz repozytorium. DAO udostępnia listę przez Flow i zapisuje produkty za pomocą funkcji zawieszającej. Schemat bazy jest eksportowany do `app/schemas`.
- `StockMateApplication` tworzy repozytorium współdzielone przez aplikację. Dane są przechowywane w prywatnej bazie urządzenia.

## Testy

Testy JUnit sprawdzają walidację danych wejściowych. Test integracyjny Robolectric uruchamia główną aktywność, dodaje produkt przez formularz i sprawdza listę, sumę na pulpicie, historię oraz ekran ustawień. Działa na JVM z symulowanym Androidem API 35.
