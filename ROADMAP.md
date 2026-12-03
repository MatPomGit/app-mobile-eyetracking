# app-mobile-eyetracking: roadmapa

**Wersja przeglądu:** 1.0.1 · **Data:** 2026-12-03

## Stan i granice

Android ma szkielet UI, nawigację i typowany [kontrakt pomiaru](docs/measurement_contract.md). Istniejący [test E00](app/src/test/java/com/edu/eyetracking/measurement/E00SoftwareQualificationTest.kt) sprawdza syntetyczne odtworzenie próbek z monotonicznym czasem i uproszczoną kalibracją oraz reprezentację nieważnych próbek. Nie uruchamia kamery, rzeczywistego estymatora, dopasowania kalibracji ani eksportu badawczego. Pełny przepływ nie jest jeszcze gotowy. [Stan projektu](PROJECT_STATE.yaml) i [plan badań](docs/research_plan.md) pozostają źródłami etapów i dowodów. Kompilacja Androida, obraz z kamery, odtworzenie fixture i pomiar u uczestnika to różne bramki.

## Najbliższe etapy

| Priorytet | Wynik | Warunek odbioru |
| --- | --- | --- |
| P0, E00 | Jedna cienka ścieżka: kamera z monotonicznym czasem, wersjonowany estymator, odrębna kalibracja, kontrola jakości i eksport. Odbiór integracji: [#8](https://github.com/MatPomGit/app-mobile-eyetracking/issues/8). | Uzupełnić istniejący test syntetyczny o test integracyjny. Sprawdzić obrót, odbicie, separację celów kalibracyjnych i testowych, powody braku próbki oraz wersję schematu eksportu. Nie zapisywać surowego filmu. Brak próbki nie przyjmuje wartości `(0,0)`. |
| P0, E01 | Zamrozić protokół i zasady zgód przed zebraniem danych ([#9](https://github.com/MatPomGit/app-mobile-eyetracking/issues/9)). Potem osobno ocenić powtarzalność kalibracji i cele odłożone ([#10](https://github.com/MatPomGit/app-mobile-eyetracking/issues/10)). | Po przejściu E00 udokumentować niezależne cele, warunki, reguły wykluczenia, błąd, precyzję, brakujące próbki i udział nieudanych kalibracji. Nie stroić na końcowych celach oceny. |
| P1, E02–E03 | Ocenić prespecyfikowane warunki dystansu, pozy głowy, oświetlenia i klas urządzeń ([#11](https://github.com/MatPomGit/app-mobile-eyetracking/issues/11)). | Raport per uczestnik i per urządzenie przed agregacją, wraz z błędami i odsetkiem niepowodzeń. Wnioski ograniczyć do sprawdzonych warunków. |
| P2, E04 | Porównać zewnętrzny eyetracker tylko przy dostępie do referencji i ustalonym protokole synchronizacji ([#12](https://github.com/MatPomGit/app-mobile-eyetracking/issues/12)). | Rozdzielić wyniki trafiania w cele ekranowe od zgodności z referencją. Braku referencji nie przedstawiać jako równoważności z urządzeniem laboratoryjnym. |

## Zależności i publikacja

Najpierw odebrać neutralną syntetyczną próbkę na granicy eksportu i [lib-eye](https://github.com/MatPomGit/lib-eye/blob/main/ROADMAP.md). Biblioteka jest kandydatem do analizy po eksporcie, nie zależnością Androida ani warunkiem implementacji kamery. Synchronizację z zewnętrznym urządzeniem rozważyć dopiero dla E04. Priorytetem publikacji P01 pozostaje [audyt roszczeń i odtwarzalności](https://github.com/MatPomGit/app-mobile-eyetracking/issues/13); nie obiecywać trafności klinicznej ani nie uzależniać pierwszego wyniku od pełnego przeprojektowania UI ([#16](https://github.com/MatPomGit/app-mobile-eyetracking/issues/16)).
