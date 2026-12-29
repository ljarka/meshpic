# Zadania

Kolejność zaczyna od ryzyka. Po każdym etapie jest **bramka**: decyduje właściciel.

## Etap 0: czy telefon to udźwignie (0 zł)

- [ ] **T-001 (właściciel). Local Dream na telefonie.** Model Absolute Reality, najlepiej NPU, 512×512, 20 kroków.
  Zapisz: czy są modele NPU, czas obrazu, temperaturę po 5 obrazach.
  *Gotowe:* wynik wpisany niżej. Cel: do 60 s na obraz.

- [x] **T-002. ThinkNode M1.** Odczytane 2026-12-29: Meshtastic 2.7.26, EU_868, MEDIUM_FAST, 79 znanych węzłów,
  1 słyszany bezpośrednio. **Nie zmieniamy oprogramowania.**
- [ ] **T-003. Pierwszy pakiet binarny.** Aplikacja wysyła 165 B na porcie `PRIVATE_APP`, na osobnym kanale, z
  `hopLimit = 0`. Po T-213, na kanale utworzonym w aplikacji. Odbioru jednym radiem nie potwierdzimy.

## Etap 1: laboratorium na Macu (0 zł)

- [x] **T-101. Szkielet `lab/` i zdjęcia.** Zamiast zdjęć właściciela na razie COCO val2017 bez ludzi: 12 zdjęć do
  strojenia i 10 do oceny, każde z trzema podobnymi.
- [x] **T-102. Miniatura.** DCT, koder arytmetyczny, ustawienia dobierane do zdjęcia. Koder neuronowy niesprawdzony.
- [x] **T-103. Opis.** Statystyka par słów z podpisów COCO: **0,9 B na słowo** na nieznanych podpisach.
- [ ] **T-104. Pakiet.** Koder i dekoder gotowe, nigdy ponad 165 B, losowe bajty nie wywracają dekodera. Zostały
  `vectors/` i zamrożenie formatu po bramce 1.
- [x] **T-105. Opisy z modelu.** `gemma4:e4b-mlx`, ok. 0,5 s na zdjęcie na Macu. Zdarzają się błędy (biało-bury kot jako
  „tabby”), więc nadawca musi móc poprawić opis.
- [x] **T-106. Generowanie.** Na Macu LCM Dreamshaper v7 (SD 1.5, MIT), 8 kroków, ok. 1–2 s. Na telefonie
  (`lab/phone.py`, Snapdragon SM7750, Absolute Reality w wersji CPU/GPU, 10 kroków): **59, 60 i 118 s** na obraz,
  trzy obrazy z zestawu oceny, jakość na oko podobna do Maca. Wersja **NPU** (Hexagon V73),
  20 kroków, 512 × 512: **14,6–14,8 s**, dziesięć obrazów z rzędu bez spowolnienia. Zwykle trafia w układ i kolory,
  ale zmniejszyła słonia i pokazała motocykl z innej strony. Do sprawdzenia przed T-205: czy biblioteki NPU
  (Qualcomm QNN) wolno dołączyć do aplikacji na GPL-3.0; jeśli nie, zostaje GPU z modelem o małej liczbie kroków.
- [ ] **T-107. Raport.** Ślepy test (`lab/page.py`), osoba 1, 2026-12-29: **8 z 10** rozpoznanych, obraz lepszy od
  plamki **10 z 10**. Pomyłki: oba zdjęcia jedzenia. Brakuje drugiej osoby.

Wnioski ze strojenia (mała próba, ocena programem CLIP, więc tylko wskazówka):
- Dłuższy opis (35–45 słów) nie pomógł. Zostaje krótki, do 28 słów, a wolne bajty bierze miniatura.
- Przeniesienie rozmytych kolorów z miniatury na gotowy obraz nic nie kosztuje i wygląda wierniej.
- `strength` 0,6 trzyma układ, ale zostawia rozmycie; 0,75 to rozsądny środek.
- Większa miniatura z trzech pakietów nie dała wyraźnej poprawy, więc D2 zostaje.
- Na świeżym zestawie program rozpoznał 4 z 10 obrazów. Rozstrzyga człowiek.

- [ ] **T-108. Rysunek zamiast plamki** (pomysł właściciela, 2026-12-29). Kreski wektorowe: sieć HED wskazuje linie, które
  narysowałby człowiek, a pakiet niesie tylko punkty załamania. Prosta scena to 50–80 B, złożona do 125 B. U odbiorcy AI
  (ControlNet scribble) rysuje według kresek. Wnioski:
  - Same kreski gubią kolory. Najlepsze jest połączenie: kreski i 32 B rozmytego koloru.
  - Linie trzeba wygładzić i prowadzić nimi tylko pierwszą połowę rysowania, inaczej wychodzi „origami”.
  - Program ocenia połączenie podobnie jak plamkę (8 z 12 wobec 7 z 12, na świeżym zestawie 4 z 10 wobec 4 z 10). Na oko
    układ bywa wierniejszy, ale sceny pełne szczegółów (kuchnia, pizza) zyskują mało.
  - Koszt: dwa dodatkowe modele, u nadawcy ok. 30 MB, u odbiorcy ok. 720 MB. Szybkość na telefonie niezmierzona.
  - Osoba 1, 2026-12-29: gotowy obraz z rysunku lepszy w **7 z 10**, podgląd z kreskami lepszy w **0 z 10**. Kresek więc
    nie pokazujemy. 7 z 10 u jednej osoby to wskazówka, nie dowód (przypadkiem zdarza się w ok. 17% prób).
  - Niesprawdzone: podgląd z samych 32 B koloru. W teście plamka miała ok. 130 B, więc w pakiecie z rysunkiem byłaby gorsza.
  - Propozycja: zaczynamy od plamki, a w formacie zostawiamy miejsce na kreski. Wracamy do nich po pomiarze na telefonie.

**Bramka 1.** Idziemy dalej, jeśli w ślepym teście co najmniej dwóch osób wariant C ma **≥ 80%** trafień
(zgadywanie daje 25%) i oceniający wolą C od A w **≥ 70%** par. Gdy C przegrywa, a D wygrywa, wracamy do decyzji D2.

## Etap 1R: aplikacja i radio (0 zł, niezależny od etapu 1)

Może iść równolegle z laboratorium, bo nie zależy od bramki 1. Zaczyna od T-201 (szkielet).

- [ ] **T-210. Połączenie Bluetooth.** Wyszukanie radia, parowanie PIN-em z ekranu, stan połączenia, ponowne łączenie.
  Przez `meshtastic-sdk` (GPL-3.0 zaakceptowane 2026-12-29). Kod gotowy, bez usługi w tle: połączenie działa, gdy
  aplikacja jest otwarta. Na telefonie działa wyszukanie i połączenie (2026-12-29). Do sprawdzenia: parowanie od zera
  i ponowne łączenie po utracie zasięgu.
- [x] **T-211. Lista kanałów i węzłów, tylko odczyt.** 6 kanałów i 79 węzłów z radia właściciela, przez USB
  i przez Bluetooth na telefonie (2026-12-29). Lista pokazuje numer kanału, bo nazwy się powtarzają.
- [ ] **T-212. Wiadomości.** Kanały i wiadomości bezpośrednie, historia na telefonie, praca w tle, powiadomienia
  (2026-12-29, [ADR 0007](decisions/0007-friendly-client.md)). Na telefonie sprawdzone: wysłanie na prywatnym kanale,
  praca w tle, samodzielne ponowne łączenie. Odbiór z prawdziwej sieci też działa.
  Do sprawdzenia: powiadomienie i wiadomość bezpośrednia.
- [x] **T-213. Tworzenie kanału.** Nazwa, losowy klucz, pierwsze wolne miejsce, kopia przed zmianą, QR i link
  ([ADR 0008](decisions/0008-adding-channels.md)). Sprawdzone na ThinkNode 2026-12-29: osobne narzędzie przez USB
  widzi nowy kanał, a pozostałe siedem miejsc jest bez zmian.
- [ ] **T-214. Dołączanie do kanału.** Z linku działa w testach. Brakuje skanowania kodu w aplikacji (uprawnienie do
  aparatu) i próby z drugim radiem. Potem usuwanie kanału i przywracanie z kopii.

- [x] **T-215. Zdjęcie w aplikacji, bez wysyłania.** Aparat lub galeria bez żadnych uprawnień, opis wpisywany ręcznie po
  angielsku, podgląd tego, co dotrze. Kodek `:core:codec` zgodny z laboratorium. Sprawdzone na emulatorze 2026-12-29
  (galeria, aparat, obrót ekranu).
- [ ] **T-216. Wysyłanie i odbieranie zdjęć.** Port `PRIVATE_APP`, potwierdzenie, plamka z opisem w rozmowie. Wymaga zgody
  właściciela na nadawanie i zamrożenia formatu; odbiór da się sprawdzić dopiero z drugim radiem.

**Bramka 1R.** Właściciel przez tydzień używa własnej aplikacji zamiast oficjalnej.

## Etap 2: obrazy w aplikacji, z udawanym radiem (0 zł)

- [x] **T-201. Aplikacja z szablonu** w głównym katalogu repo; `lab/` będzie obok.
- [ ] **T-202. `:core:codec` w Kotlinie.** *Gotowe:* te same `vectors/` co w Pythonie, bajt w bajt.
- [ ] **T-208. Zdjęcie:** aparat (CameraX) i systemowy wybór zdjęć (bez uprawnienia do galerii), kadrowanie, podgląd
  tego, co zostanie wysłane. *Kolejność:* przed T-203.
- [ ] **T-203. Wysyłanie i odbiór przez `FakeTransport`:** opóźnienie, gubienie, duplikaty, zła kolejność.
- [ ] **T-204. Opis na telefonie.** Najpierw pole ręczne. Potem test: ML Kit GenAI (sprawdź `checkFeatureStatus` na
  tym telefonie) i mały model lokalny. Nie trzymaj go w pamięci razem z modelem obrazów.
- [ ] **T-205. Silnik obrazów w aplikacji.** Krótka próba kandydatów, np. stable-diffusion.cpp, MNN i Qualcomm QNN:
  obraz → obraz, czas i RAM na tym telefonie, licencja. Decyzja jako ADR. Nie kopiujemy kodu Local Dream.
- [ ] **T-207. Pobieranie modeli po instalacji.** Ekran z dwoma pakietami, rozmiar i wolne miejsce przed startem,
  domyślnie tylko Wi-Fi, wznawianie, suma SHA-256, działanie w tle z powiadomieniem, usuwanie. Lista modeli z numerem
  wersji i licencją. *Gotowe:* przerwane pobieranie wznawia się, uszkodzony plik jest odrzucany, a po pobraniu
  wszystko działa w trybie samolotowym. *Kolejność:* przed włączeniem modeli na stałe w T-204 i T-205.
- [ ] **T-206. Album.** Surowy pakiet, opis, ilustracja, model i data. Ponowne tworzenie obrazu z pakietu.

**Bramka 2.** Na czystym telefonie: instalacja, pobranie modeli, tryb samolotowy, zdjęcie, wynik. Właściciel wysłał i „odebrał” 10 obrazów na telefonie i **nadal ma ochotę** to robić. Dopiero wtedy
kupujemy drugie radio.

## Etap 3: prawdziwe radio (brakuje drugiego)

- [ ] **T-301. Drugie radio.** Właściciel ma już Elecrow ThinkNode M1 (2026-12-29). Drugie dowolne na 868 MHz, wspierane
  przez Meshtastic, z Bluetooth i anteną. Przedtem: mapa węzłów w okolicy, aktualne limity nadawania w Polsce.
- [ ] **T-302. Obrazy przez prawdziwe radio.** Podłącz kodek do połączenia z T-210, port `PRIVATE_APP`.
- [ ] **T-303. Dwa telefony, tryb samolotowy z włączonym Bluetooth.** *Gotowe:* 20 obrazów w domu, ≥ 95% dociera.
- [ ] **T-304. Spacer.** Zasięg, siła sygnału i straty zapisane w albumie.

**Bramka 3.** Działa poza domem. Decyzja: zostaje dla nas czy pokazujemy światu.

## Etap 4: dalej (nie planujemy szczegółów przed bramką 3)

- Publikacja, ew. numer portu w Meshtastic lub typ danych w MeshCore
- Kanał lokalny: pogoda, ostrzeżenia, awarie jako krótkie kody, bez AI u odbiorcy
- Coroczne odtwarzanie starego albumu nowym modelem

## Wyniki

Brak.
