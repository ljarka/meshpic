# Specyfikacja

## Cel

Pokazać i dać do ręki coś, co wydaje się niemożliwe: obraz przesłany między telefonami bez internetu i sieci
komórkowej, w jednej krótkiej wiadomości LoRa.

**Pytanie, od którego zależy projekt:** czy z ok. 150 bajtów powstaje obraz, w którym człowiek rozpoznaje oryginał,
i czy AI daje coś ponad samą rozmytą miniaturę? Dlatego sprawdzamy to przed aplikacją i przed zakupem radia.

## Czego chce właściciel (2026-12-29)

- Zdjęcia przesyłamy przez sieć mesh LoRa.
- W aplikacji można **zrobić zdjęcie albo wybrać je z telefonu**.
- Lokalny model AI zamienia zdjęcie na bardzo małą postać. Aplikacja po drugiej stronie odtwarza z niej obraz,
  też **lokalnym modelem**.
- Modele **pobierają się po instalacji**, z poziomu aplikacji, tak jak w Local Dream. Plik APK zostaje mały.
- To jedna aplikacja, która umie i wysyłać, i odbierać.
- Aplikacja sama **łączy się z radiem, pokazuje kanały i tworzy nowe**. Oficjalna aplikacja Meshtastic nie jest
  potrzebna na co dzień.

**Poza zakresem:** dokumentowanie szkód i sytuacje alarmowe, wierne odtwarzanie twarzy, wideo, iPhone, własny serwer.

## Jak to działa

| Krok | Gdzie | Co |
|---|---|---|
| 0. Zdjęcie | telefon nadawcy | aparat w aplikacji albo systemowy wybór zdjęcia, kadrowanie |
| 1. Opis | telefon nadawcy | lokalny model językowy, który widzi obrazy, pisze krótki opis po angielsku; nadawca może go poprawić |
| 2. Miniatura | telefon nadawcy | zwykły kod: kilkadziesiąt współczynników obrazu, bez AI |
| 3. Podgląd | telefon nadawcy | nadawca widzi opis i plamkę, czyli dokładnie to, co wyśle |
| 4. Radio | Meshtastic | jeden pakiet binarny na prywatnym kanale |
| 5. Od razu | telefon odbiorcy | opis i rozmyta plamka |
| 6. Po chwili | telefon odbiorcy | ilustracja: model obrazów rysuje na plamce według opisu |

**Dwa modele, dwie role.** Model językowy (LLM) rozumie zdjęcie i pisze opis, ale sam nie rysuje. Rysuje osobny model
obrazów. U odbiorcy LLM może wcześniej rozwinąć krótki opis w dokładniejszy prompt; czy to pomaga, sprawdza T-107.

| Pakiet modeli | Potrzebny do | Rozmiar (szacunek) |
|---|---|---|
| „Wysyłanie” | opisywania zdjęć | 0,5–4 GB |
| „Odtwarzanie” | rysowania ilustracji | 1–2 GB |

Bez modeli aplikacja też działa: opis wpisuje się ręcznie, a odbiorca widzi opis i plamkę.

Słabszy telefon zostaje na kroku 5. To pełnoprawny wynik, a nie błąd.

## Decyzje

| Nr | Decyzja | Powód |
|---|---|---|
| D1 | Najpierw laboratorium na Macu, potem aplikacja, na końcu radio | Najtańsze sprawdzenie największego ryzyka |
| D2 | Jeden obraz = jeden pakiet | Prosty, uczciwy dla sieci, nie trzeba składać części |
| D3 | Opis **i** miniatura | Opis mówi, co widać; miniatura gdzie i w jakich kolorach |
| D4 | Wynik jest ilustracją z podpisem „odtworzone przez AI” | Nikt nie weźmie go za prawdziwe zdjęcie |
| D5 | **Meshtastic**, port `PRIVATE_APP` (zmiana z MeshCore, 2026-12-29) | Radio właściciela już na nim działa i słyszy 79 węzłów, 74 w ciągu doby. Limit 165 B zostaje, więc pakiet pasuje też do MeshCore |
| D6 | Opis po angielsku, kodowany stałym słownikiem słów | SD 1.5 rozumie angielski; słowo zajmuje ok. 1,5 bajtu |
| D7 | Silnik obrazów jest **w naszej aplikacji**. Local Dream służy tylko do prób w etapach 0–1 | Użytkownik instaluje jedną aplikację |
| D9 | Modele pobierane po instalacji, osobno do wysyłania i odtwarzania | Mały APK; każdy pobiera tylko to, czego używa |
| D10 | Miniaturę liczy zwykły kod, chyba że mały koder neuronowy wygra w T-102 | Prostsze i identyczne na każdym telefonie |
| D11 | Aplikacja jest klientem Meshtastic: kanały, wiadomości, węzły. Obrazy są jej funkcją | Przydaje się nawet, gdy obrazy odpadną w bramce 1; posłuży też kanałowi lokalnemu |
| D12 | Z radiem rozmawiamy przez oficjalne [meshtastic-sdk](https://github.com/meshtastic/meshtastic-sdk) (Kotlin, Bluetooth, GPL-3.0) | Nie piszemy protokołu sami. SDK jest przed 1.0, więc przypinamy wersję i chowamy je w `:core:radio` |
| D8 | Android, z `agentic-app-development-template` | Sprawdzony szkielet właściciela |

## Architektura

```
lab/              Python (uv): kodeki, generowanie, raport                  etap 1
vectors/          pakiety wzorcowe: Python i Kotlin dają identyczny wynik   etap 1
:core:radio       radio Meshtastic za kontraktem RadioRepository            jest
:feature:radio    wyszukiwanie, kanały, węzły                               jest
:core:codec       czysty Kotlin: pakiet, opis, miniatura                    etap 2
:core:describe    interfejs Describer: ręczny | model lokalny               etap 2
:core:render      interfejs Renderer: tylko plamka | silnik w aplikacji     etap 2
:core:models      lista modeli, pobieranie, sprawdzanie, usuwanie           etap 2
```

Kodek istnieje dwa razy (Python do eksperymentów, Kotlin w aplikacji). Zgodności pilnują wektory wzorcowe.

## Zgodność między telefonami

- Opis i miniatura dekodują się wszędzie **identycznie**: liczby całkowite, stały słownik z numerem wersji.
- Ilustracja może się różnić między telefonami, bo zależy od układu i modelu. Ziarno liczymy z numeru wiadomości,
  więc na tym samym telefonie ten sam pakiet daje ten sam obraz.

## Kanały

- Radio ma 8 miejsc: 1 główny kanał i do 7 dodatkowych. Kanał to nazwa i klucz zapisane **w radiu**.
- Aplikacja pokazuje listę kanałów, tworzy prywatny z losowym kluczem 256 b, udostępnia go kodem QR i dołącza z QR.
- Kanału głównego ani ustawień radiowych aplikacja nie zmienia. Usunięcie i nadpisanie wymaga potwierdzenia, a przed
  każdą zmianą zapisuje kopię dotychczasowych kanałów na telefonie.
- Klucze nie trafiają do logów, zrzutów ekranu ani kopii w chmurze.
- Z radiem po Bluetooth rozmawia naraz jedna aplikacja, więc oficjalną trzeba wtedy rozłączyć.
  Oficjalna aplikacja usunęła w czerwcu 2026 interfejs AIDL dla innych aplikacji, więc nie da się działać przez nią.

## Zasady dla sieci i ludzi

- Domyślnie prywatny kanał i wysyłka bez przekazywania. Najwyżej jeden obraz na minutę, bez automatycznych powtórek.
- Położenie i dane EXIF nigdy nie są wysyłane.
- Opis nie zgaduje tożsamości ani cech wrażliwych osób: „a person on a bench”.
- Nadawcę w kanale da się podrobić, bo wszyscy mają ten sam klucz. Aplikacja nie udaje, że to sprawdza.

## Ryzyka

| Ryzyko | Jak sprawdzimy | Co wtedy |
|---|---|---|
| Obraz nie przypomina oryginału | bramka 1 | 2–3 pakiety na obraz albo koniec projektu |
| Sama plamka jest równie dobra | wariant kontrolny w bramce 1 | aplikacja bez AI u odbiorcy |
| Telefon za wolny lub się grzeje | T-001 | mniej kroków, 256 px, generowanie na żądanie |
| Silnik w aplikacji za wolny bez NPU | T-205 | mniejszy obraz, mniej kroków, silnik z obsługą NPU |
| Oba modele nie mieszczą się w RAM | T-204, T-205 | nigdy nie są wczytane naraz |
| Brak dobrego opisu na telefonie | T-204 | opis ręczny; model tylko podpowiada |
| Licencje, także na udostępnianie plików modeli | T-205 i T-207 | własny silnik i model z odpowiednią licencją |
| Żywa sieć w okolicy: łatwo komuś przeszkodzić | testy z `hopLimit = 0` na własnym kanale | rzadsze wysyłanie |

Licencje: Local Dream ma CC BY-NC 4.0, więc nie włączamy jego kodu. MeshCore ma MIT. Licencję wybranego modelu
sprawdzamy osobno.

## Co rośnie z czasem

Album wszystkich obrazów z opisem, datą, zasięgiem i jakością sygnału. Do tego coraz lepszy słownik oraz te same
pakiety odtwarzane co roku nowszym modelem: **stary pakiet, coraz lepszy obraz**. Dlatego zawsze zachowujemy
surowy pakiet, a nie tylko ilustrację.

## Otwarte pytania

1. Styl ilustracji: akwarela, pocztówka, rycina? Wybór po raporcie z T-107.
2. Kto poza właścicielem zrobi test rozpoznawania w bramce 1?

## Źródła faktów (sprawdzone 2026-12-29)

- MeshCore: `docs/companion_protocol.md` (165 B, polecenie `0x3E`), `docs/number_allocations.md`
- [Local Dream HTTP API](https://ld-guide.chino.icu/features/http-api): `image`, `denoise_strength`, limit 77 tokenów
