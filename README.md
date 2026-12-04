# StockMate

StockMate to aplikacja na Androida do prowadzenia małego magazynu. Pozwala zarządzać produktami, rejestrować przyjęcia i wydania oraz kontrolować stany i wartość zapasów.

**Android 6.0+ · Kotlin · Jetpack Compose · Material Design 3 · Room**

[APK do pobrania](https://github.com/Smol4/StockMate/releases/latest) · [Dokumentacja](docs/DOKUMENTACJA.md) · [Wyniki testów](docs/TESTY.md) · [Konfiguracja Firebase](FIREBASE.md)

## Zobacz aplikację

<p>
  <a href="docs/zrzuty/01-pulpit.png"><img src="docs/zrzuty/01-pulpit.png" width="220" alt="Pulpit magazynu ze stanami i wartością zapasów"></a>
  <a href="docs/zrzuty/02-produkty.png"><img src="docs/zrzuty/02-produkty.png" width="220" alt="Lista produktów z wyszukiwaniem i filtrami"></a>
  <a href="docs/zrzuty/08-raporty.png"><img src="docs/zrzuty/08-raporty.png" width="220" alt="Raport przyjęć i wydań"></a>
</p>

Zrzuty pochodzą z działającej aplikacji na emulatorze Androida. [Zobacz wszystkie 10 ekranów](docs/ZRZUTY.md).

## Funkcje

| Obszar | Co można zrobić |
| --- | --- |
| Produkty | Dodawać, edytować i usuwać produkty oraz wyszukiwać je po nazwie lub kodzie. Lista obsługuje filtrowanie i sortowanie. |
| Magazyn | Rejestrować przyjęcia PZ i wydania WZ. Aplikacja blokuje wydanie ponad stan i zachowuje historię ruchów po usunięciu produktu. |
| Skaner | Odczytywać kody QR i kreskowe aparatem albo wprowadzać kod ręcznie. |
| Pulpit i raporty | Sprawdzać wartość zapasów, niskie stany i ruch towaru. Produkty i historię można wyeksportować do CSV. |
| Dane | Pracować lokalnie w Room lub opcjonalnie zalogować się i synchronizować magazyn z Firebase. |

## Uruchomienie

1. Sklonuj repozytorium lub pobierz je przez **Code → Download ZIP** w GitHubie. Otwórz główny katalog w Android Studio.
2. Zainstaluj Android SDK 36, Build Tools 36.0.0 i Platform Tools. Wybierz Gradle JDK zgodny z konfiguracją projektu. Weryfikację wykonano z JBR 25.
3. Zsynchronizuj Gradle, wybierz moduł `app` i urządzenie z Androidem 6.0 lub nowszym, a następnie kliknij **Run**.

Tryb lokalny działa bez konta. Gotowy plik instalacyjny znajdziesz w sekcji **Assets** ostatniego wydania. Na Windows możesz też zbudować APK i uruchomić testy poleceniami:

```powershell
.\gradlew.bat :app:assembleDebug -PstockmateLocalOnly=true
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug -PstockmateLocalOnly=true
```

Zbudowany plik znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`.

## Firebase

Aby uruchomić logowanie i synchronizację, dodaj lokalnie `app/google-services.json` dla aplikacji `pl.stockmate`, skonfiguruj logowanie **Email/Password** i opublikuj reguły Firestore. Szczegóły konfiguracji i testów opisuje [FIREBASE.md](FIREBASE.md).
