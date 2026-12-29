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

- [ ] **T-101. Szkielet `lab/` i zdjęcia.** uv, testy, 20 zdjęć w `photos/`: krajobraz, zwierzę, przedmiot, budynek,
  jedzenie, wnętrze; po kilka podobnych do siebie. Bez rozpoznawalnych osób. *Właściciel:* wybiera zdjęcia.
- [ ] **T-102. Miniatura.** Koder i dekoder, budżety 60, 80 i 108 B. Porównaj zwykłe DCT z małym
  koderem neuronowym, jeśli jest gotowy i mieści się w limicie. *Gotowe:* podgląd 20 zdjęć, test limitu bajtów.
- [ ] **T-103. Opis.** Słownik z typowych opisów zdjęć, nie z naszych 20. *Gotowe:* średnio do 1,7 B na słowo,
  odczyt bez strat, także dla słów spoza słownika.
- [ ] **T-104. Pakiet i wektory wzorcowe.** Według packet.md. *Gotowe:* nigdy ponad 165 B, 100 tys. losowych
  wejść nie wywraca dekodera, `vectors/` zapisane.
- [ ] **T-105. Opisy z modelu.** Ollama `gemma4:e4b-mlx` jako przybliżenie modelu na telefonie, większy model dla
  porównania. Do 28 słów, bez zgadywania tożsamości.
- [ ] **T-106. Generowanie.** Z Maca przez `adb forward tcp:8081 tcp:8081` do Local Dream, żeby oceniać **prawdziwy**
  model z telefonu. FLUX.2 Klein z ComfyUI tylko poglądowo. `denoise_strength`: 0,6 / 0,75 / 0,85.
- [ ] **T-107. Raport.** Lokalna strona HTML: oryginał i warianty obok siebie, z liczbą bajtów:
  A sama plamka, B sam opis, C opis + plamka, D jak C w 3 pakietach, E jak C z promptem rozwiniętym przez LLM. Do tego ślepy test: „który z 4 podobnych
  oryginałów to ten?”, odpowiedzi zapisywane do pliku.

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
