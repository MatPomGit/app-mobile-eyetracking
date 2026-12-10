# Runbook app-mobile-eyetracking

## Przygotowanie
Sprawdź `git rev-parse HEAD`, `git status --short`, [AGENTS.md](../AGENTS.md), uprawnienia i dostępne zasoby. Używaj izolowanego środowiska; wersje zależności zgodnie z [CI](../.github/workflows/android-pr-validation.yml). Nie uruchamiaj niezaufanych PR na stałym runnerze.

## Weryfikacja i uruchomienie
```bash
./gradlew --no-daemon assembleDebug testDebugUnitTest
```

Uruchom Gradle na zainstalowanym JDK 21. Ustaw JAVA_HOME, jeśli system domyślnie wybiera inny JDK. Użyj Android SDK 36.1 i sprawdź obecność wymaganego android.jar. Instaluj APK debug jedynie na zatwierdzonym emulatorze lub urządzeniu testowym. Przed sesją sprawdź zgodę, kalibrację, uprawnienia kamery i miejsce na dane; zatrzymaj sesję w razie utraty jakości lub zgody. Nie traktuj testów jednostkowych jako walidacji pomiaru fizjologicznego ani klinicznego.

## Diagnostyka przedniej kamery

Na zatwierdzonym urządzeniu otwórz **Pomiary** i wybierz **Włącz przednią kamerę**. Po zgodzie Androida poczekaj na podgląd, wybierz **Zatrzymaj** i użyj **Zapisz raport JSON**. W oknie systemowym wybierz lokalny katalog. Raport zawiera liczbę dostarczonych klatek, liczbę odrzuconych znaczników czasu, odstęp między pierwszą i ostatnią przyjętą klatką oraz średnią kadencję dostarczania. Kadencja dotyczy klatek dostarczonych do analizatora. Nie określa dokładności śledzenia, liczby zgubionych klatek ani opóźnienia sensora. Aplikacja nie zapisuje klatek, absolutnych znaczników czasu ani identyfikatorów.

Na urządzeniu sprawdź udany podgląd, odmowę zgody, brak przedniej kamery, zatrzymanie, zapis raportu, powrót z tła i wyjście z zakładki. Po opuszczeniu zakładki lub przejściu w tło kamera zwalnia zasoby. Ponowne włączenie wymaga przycisku. Po anulowaniu okna eksportu lub błędzie raport pozostaje dostępny do ponownej próby w tym ekranie.

## Diagnostyka i zatrzymanie
Przy FAIL zapisz pierwszy błąd, dokładny SHA, polecenie i wersje narzędzi. Napraw przyczynę i powtórz właściwy test. Zatrzymuj tylko własne procesy, zachowaj wyniki częściowe. Brak danych lub środowiska oznacz NOT_RUN/UNAVAILABLE.

## Odtworzenie i odbiór
Zabezpiecz konfiguracje i wyniki w uprawnionym magazynie; odtwórz poprzedni zweryfikowany SHA w osobnym katalogu i ponownie uruchom kontrole. Nie wykonuj force-push ani automatycznego usuwania danych. W PR zapisz wyniki PASS/FAIL/NOT_RUN oraz blokady. Publikacja i zmiany produkcyjne wymagają odrębnej zgody.

## Rzeczywista aparatura
Przy rzeczywistym połączeniu korzystaj z uprawnionej lokalnej kopii [Devices](https://github.com/MatPomGit/devices), przypiętego SHA i zatwierdzonego `equipment_id`. Tam utrzymywane są specyfikacje, procedury kalibracji, kontrakty połączeń i sondy diagnostyczne. Nie kopiuj prywatnego inwentarza. Testy offline, mock oraz CI nie wymagają Devices. Brak sprzętu lub dostępu oznacza NOT_RUN; nie potwierdza kompatybilności.

## Actions Storage

Stosuj politykę AGENTS.md. Walidacja Androida zachowuje kod wyjścia i tekstowy log Gradle; raporty XML i paczki nie są przesyłane. Cache Gradle wyłączony. Pełne raporty pozostają w lokalnym ignorowanym build/.

Przed kompilacją workflow PR wykonuje statyczną kontrolę `.github/workflows` i `.github/actions`. Zmiany w tych katalogach są objęte tym samym wyzwalaczem PR. Lint nie zastępuje kontroli kodu pośredniego.
