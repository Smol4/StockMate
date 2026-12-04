# Testy StockMate

Poniżej wyniki ostatniej weryfikacji aplikacji. Testy sprzętowego odczytu kodów i synchronizacji z produkcyjnym projektem Firebase pozostają do wykonania.


| Próba | Wynik |
| --- | --- |
| Synchronizacja Gradle i kompilacja Debug | Pomyślnie dla APK demonstracyjnego oraz wariantu lokalnego Firebase. |
| Testy JVM (JUnit, Robolectric i Compose UI) | 33 uruchomione, 33 zaliczone, 0 niezaliczonych. |
| Firebase Auth i reguły Firestore (Node.js) | 3 uruchomione, 3 zaliczone, 0 niezaliczonych. |
| Test instrumentalny przez AndroidJUnitRunner i ADB | 1 uruchomiony, 1 zaliczony, 0 niezaliczonych. Dwa niezależne SDK z osobnymi bazami współdzieliły testowy magazyn. Dwa konkurencyjne wydania z zapasu 5 szt. pozostawiły 1 szt. i jeden konflikt. Powtórzenie zdarzenia nie zdublowało ruchu. |
| Android Lint | 0 błędów, 23 ostrzeżenia. Głównie sugestie wersji zależności i narzędzi. |
| Magazyn na emulatorze | Dodano produkt, zmieniono kategorię, przyjęto 10 szt., odrzucono wydanie 11 szt. i wydano 3 szt. Stan 7 szt. pozostał po ponownym uruchomieniu. Widoczna była historia produktu. Testy UI sprawdziły też usunięcie produktu, a testy Room zachowanie historii. |
| Analiza i eksport | Otworzono pulpit i raporty. Oba pliki wyeksportowano przez systemowy selektor. Odczytano CSV z kodowaniem UTF-8 BOM i potwierdzono stan 7 szt. oraz wpisy PZ i WZ z prawidłowymi stanami po operacji. |
| Skaner | Wpisanie kodu ręcznie otworzyło właściwy produkt i stan. Na AVD odmówiono dostępu do aparatu i potwierdzono dostępność wpisywania ręcznego. Po przyznaniu uprawnienia CameraX otworzył wirtualny aparat, a po wyjściu rejestr kamery pokazał pustą listę aktywnych klientów. Testy UI objęły nieznany kod, duplikat oraz powrót do formularza. |
| Konto na emulatorze Androida | Zarejestrowano konto w emulatorze Auth, włączono synchronizację, przesłano testowy produkt do Firestore i uzyskano pustą kolejkę. Po wylogowaniu nadal był dostępny oddzielny magazyn gościa. Usługowy test resetu hasła wykonano w emulatorze Auth. |

Testy JVM sprawdzają też zachowanie danych i kolejki po utracie potwierdzenia, granice stanu, dokładność wartości magazynu, zakres raportów w dniu zmiany czasu i ochronę pól CSV przed formułami.

Instrukcja uruchomienia testów Androida jest w [README](../README.md), a testów backendu w [FIREBASE.md](../FIREBASE.md).
