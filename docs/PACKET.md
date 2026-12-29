# Pakiet v1 (propozycja, zamrażamy po bramce 1)

Limit: **165 bajtów**. Tyle mieści MeshCore, a Meshtastic pozwala na trochę więcej, więc pakiet pasuje do obu.
W Meshtastic wysyłamy go na porcie `PRIVATE_APP` (256), w MeshCore byłby to typ `0xFFFF`. Liczby są little-endian.

| Bajty | Pole | Uwagi |
|---|---|---|
| 0 | wersja (4 b) + rodzaj (4 b) | wersja 1; rodzaj 1 = obraz, 2 = wizytówka (pseudonim) |
| 1–4 | nadawca | losowy numer, nadany przy instalacji |
| 5–6 | numer wiadomości | z nadawcą daje ziarno i usuwa duplikaty |
| 7–9 | czas | minuty od 2026-01-01 UTC, wystarczy na ok. 31 lat |
| 10 | proporcje (4 b) + styl (4 b) | z ustalonej listy |
| 11 | długość opisu w bajtach | |
| 12… | opis | zwykle 15–25 B, najwyżej 50 B |
| reszta | miniatura | zwykle ok. 130 B; dostaje wszystko, czego nie zużył opis |

Nie dodajemy własnej sumy kontrolnej, bo pakiety LoRa mają już CRC. MeshCore nie podaje nadawcy ani czasu, dlatego
są w nagłówku, choć Meshtastic nadawcę podaje sam.

## Opis

- Koder arytmetyczny: im bardziej słowo pasuje do poprzedniego, tym mniej kosztuje. Średnio 0,9 B, więc 28 słów to ok. 25 B.
- Słowo spoza słownika: kod ucieczki i litery. Droższe, ale nic nie ginie.
- Raz wydany słownik się nie zmienia. Nowy słownik oznacza nową wersję pakietu.

## Miniatura

Kandydat: DCT w przestrzeni jasność + dwa kolory, więcej współczynników na jasność, stałe tablice kwantyzacji,
arytmetyka całkowita. Podział bajtów między opis a miniaturę ustala T-107.

## Rysunek (później)

Rodzaj 3 zostawiamy na obraz z kreskami wektorowymi obok miniatury (T-108). Starsza aplikacja pokaże wtedy
„nowsza wersja”.

## Odporność

Nieznana wersja, zła długość lub nieznany słownik: pakiet zapisujemy, pokazujemy „nowsza wersja”, bez awarii.
Dane z radia są niezaufane, więc dekoder ma testy na losowych bajtach.

## Czas nadawania

Meshtastic, ustawienie okolicy MEDIUM_FAST: pełny pakiet to poniżej 1 s na odcinek. Dla porównania MeshCore
EU/UK Narrow (869,618 MHz, 62,5 kHz, SF8, CR 4/8): pełny pakiet to ok. 1,6 s na jeden odcinek. Przy limicie
10% daje to przerwę ok. 15 s. Każdy przekaźnik nadaje pakiet jeszcze raz.
