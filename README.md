# Live Player Coach – 5v5 Kispálya GPS & Teljesítménykövető

Valós idejű, többeszközös sport-telemetria rendszer **5v5 kispályás focihoz (40×20 m)** két csapattal (**Fehér** és **Fekete**, csapatonként 1 kapus + 4 mezőnyjátékos).

## Rendszer felépítése

| Komponens | Hol fut? | Mire való? |
|---|---|---|
| **Backend szerver** (`src/`) | Laptop / PC (Node.js + Express + TypeScript + MongoDB) | Valós idejű SSE adatszinkron, session/meccs vezérlés, szerveroldali sprint- és teljesítmény-analitika, adatbázis mentés |
| **Web Coach Dashboard** (`public/coach/`) | Böngésző (Windows / macOS / Tablet) | Session & játék irányítás, 60 FPS élő 40×20 m kispálya nézet, játék végi teljesítmény-összesítő, rekordok, érdekességek, mentett meccsek |
| **Android Játékos app** (`app/`) | Játékosok Android telefonjai (Jetpack Compose) | Csatlakozás a Wi-Fi szerverhez és az aktív sessionhöz, csapat + mezszám zárolás (`#1–#5`), élő GPS (pozíció, sebesség, táv) és pulzus küldése |

---

## Előfeltételek és telepítés

- **Node.js 18+** és **npm**
- **Android Studio** (a játékos alkalmazás telefonra telepítéséhez)
- **Közös Wi-Fi hálózat** vagy **mobil hotspot** (a laptop/szerver, a tablet/böngésző és a játékos telefonok legyenek azonos hálózaton)
- *(Opcionális)* **MongoDB Atlas** vagy helyi MongoDB a meccsek tartós mentéséhez *(enélkül is működik az alkalmazás memóriás módban)*

### 1. Backend előkészítése

1. Telepítsd a függőségeket a projekt gyökérmappájában:
   ```bash
   npm install
   ```
2. Hozz létre egy `.env` fájlt a `.env.example` alapján:
   ```env
   PORT=3000
   NODE_ENV=development
   MONGODB_URI=mongodb+srv://<felhasznalo>:<jelszo>@<cluster>.mongodb.net/live_player_coach
   ```
3. Indítsd el a backend szervert:
   ```bash
   # Fejlesztői mód (automatikus újraindulással)
   npm run dev

   # Vagy fordított (production) mód
   npm run build
   npm start
   ```
   Indításkor a konzol kiírja az elérési címeket, például:
   ```text
   Server listening on port 3000
   Web Coach (local): http://localhost:3000/coach
   Web Coach (Wi-Fi): http://192.168.1.42:3000/coach
   Android App Backend URL: http://192.168.1.42:3000/
   ```

> **Windows tűzfal tipp:** Ha a telefonok vagy a tablet nem érik el a laptopon futó szervert, engedélyezd a **Node.js** alkalmazást / a **TCP 3000**-es bejövő portot a Windows Tűzfalban (Privát hálózat).

### 2. Android Játékos app telepítése

1. Nyisd meg a projektet **Android Studio**-ban.
2. Csatlakoztasd a játékos Android telefonját (USB hibakereséssel) és futtasd a **Debug** buildet (`app`).
   - *Megjegyzés:* A helyi Wi-Fi (`http://`) kommunikáció Debug buildben van engedélyezve.
3. Az első indításkor fogadd el a **Pontos helymeghatározás (GPS)** és az **Értesítések** engedélyeket (utóbbi a háttérben futó GPS szolgáltatáshoz szükséges).

---

## Használati útmutató (Meccs lebonyolítása lépésről lépésre)

### 1. lépés – Web Coach megnyitása és Session indítása
1. Nyisd meg a böngészőben (laptopon vagy tableten) a szerver által kiírt **Web Coach** címet:
   - Saját gépen: `http://localhost:3000/coach`
   - Tableten / másik eszközön ugyanazon a Wi-Fi-n: `http://<SZERVER-IP>:3000/coach`
2. Az **1. Session** sávban add meg az edzés/meccs nevét (pl. `5v5 Edzés`), majd kattints a **Session indítása** gombra.
   - Ekkor létrejön egy **4 karakteres Session kód** (`SESSION NYITVA` állapot). A meccs stopperórája ilyenkor **még nem indul el**, a játékosok nyugodtan csatlakozhatnak.

### 2. lépés – Játékosok csatlakozása Android telefonon
1. Nyisd meg a **Live Player** alkalmazást a telefonon.
2. A felső **Wi-Fi szerver** kártyán add meg a laptop Wi-Fi IP-címét (elég pl. `192.168.1.42` – a `http://` és a `:3000` automatikusan kiegészül) és nyomj a **Mentés** gombra.
   - Sikeres kapcsolódásnál zöld jelzés jelenik meg, és automatikusan betöltődik az aktív Session kódja.
3. Válaszd ki a csapatod (**Fehér** vagy **Fekete**), majd a pozíciód és mezszámod:
   - **`#1` – Kapus (GK)**
   - **`#2–#5` – Mezőnyjátékos**
   - A mások által már lefoglalt helyek piros *Foglalt* jelzéssel jelennek meg.
4. Nyomj a **Rögzítés és GPS indítása** gombra.
   - Ezzel zárolod a helyed, elindul a háttérben futó GPS-követés (zsebre tett, lezárt képernyős telefonnál is folyamatosan küldi az adatokat), és megjelensz a Web Coach felületén.
   - Ha csapatot vagy mezszámot szeretnél váltani, a **Feloldás** gombbal bármikor szabaddá teheted a helyed.

### 3. lépés – Pálya kalibrálása és Játék indítása
1. Miután a játékosok kint állnak a **40×20 m-es 5v5 kispályán** és mindenkinél `GPS OK` látszik, kattints a Web Coach-on a **🎯 Pálya közép kalibrálása** gombra – ez a játékosok pozíciójához igazítja a pálya középpontját.
2. A **2. Játék** sávban kattints a **▶ Játék indítása** gombra:
   - Elindul a játékidő és a szerveroldali statisztikagyűjtés.
   - Bármikor használhatod a **⏸ Szünet** és **▶ Folytatás** gombokat.
   - A pályán bármelyik bábura vagy a jobb oldali listában bármelyik játékosra kattintva megtekintheted az élő adatait és a mozgáscsíkját.

### 4. lépés – Játék vége, Összesítő és Mentés
1. A meccs végén kattints a **■ Játék vége** gombra.
   - A játék lezárul (**automatikus mentés nélkül**, a Session nyitva marad), és **azonnal megnyílik a Játék Vége Teljesítmény-Összesítő**:
     - **Felső KPI kártyák:** Játékidő, össztáv (+ kispálya-hossz), összes sprint, csúcssebesség, legmagasabb pulzus.
     - **6 Különdíj / Rekordkártya:** ⚡ Leggyorsabb játékos (Villám), 🚀 Leghosszabb sprint (`≥14 km/h`, méter + másodperc + csúcssebesség), ❤️‍🔥 Legmagasabb pulzus, 🏃 Legtöbbet futó, 💥 Sprintkirály, 🧊 Jégideg.
     - **Automatikus érdekességek:** Csapatpárharc, pálya- és atlétikai kör hasonlat, leghosszabb robbanás sztorija, legintenzívebb perc, vörös zóna hős, 1. vs. 2. félidő tempótrend, kapus aktivitás.
     - **Fehér vs. Fekete csapat-összehasonlítás** kétoldalú sávokkal.
     - **Rendezhető játékostábla és Egyéni elemző:** Bármelyik játékosra kattintva látható a Z1–Z5 pulzuszóna eloszlás, a Pulzus & Sebesség idősoros grafikon, valamint a 40×20 m-es hőtérkép a valódi sprint nyilakkal (arany színnel kiemelve a leghosszabb sprint).
2. Az összesítő felső sávjában szabadon választhatsz:
   - **💾 Játék mentése (DB):** Elmenti a meccset és a teljes összesítést az adatbázisba. A főoldal alján lévő **Mentett játékok** listában bármelyik meccsre kattintva később is megnyitható ugyanez a részletes összesítő.
   - **🖨 Nyomtatás / PDF** vagy **⬇ JSON:** Az összesítés exportálása.
   - **↩ Vissza a Sessionbe (új játék):** Visszatér a pályához úgy, hogy a játékosok továbbra is csatlakozva maradnak – rögtön indítható a következő meccs (`#2`).
   - **✕ Session bezárása:** Lezárja a teljes sessiont (akár mentés nélkül is), és feloldja a csatlakozott telefonokat.

---

## Mérések működése és fontos tudnivalók

- **Pozíció, sebesség, megtett táv, sprintek:** 100%-ban a telefon **valós GPS** és **hardveres gyorsulásmérő** adataiból számolódnak. Álló helyzetben a mozgásszenzor-szűrő garantálja, hogy ne generálódjon hamis sebesség vagy távolság. Pontos méréshez **szabadtéren** használd!
- **Pulzus:** A telefon nem rendelkezik pulzusszenzorral, ezért a pulzusértékek (85–185 BPM) szimuláltak.
- **5v5 kispályás sprint detektálás:** `≥ 14.0 km/h` indulási küszöb (`≥ 11.5 km/h` fenntartással, legalább `1.5 mp` és `5.0 m` megtett távval).
- **Mobil hotspot + MongoDB Atlas:** Ha telefonról osztott hotspoton fut a rendszer és a mobilszolgáltató DNS-e elutasítja a `mongodb+srv://` lekérdezést, a backend automatikusan Google/Cloudflare DNS-re (`8.8.8.8`, `1.1.1.1`) vált át.

---

## Gyors hibaelhárítás

- **A telefon nem éri el a backendet:** Ellenőrizd, hogy a telefon és a laptop azonos Wi-Fi-n/hotspoton van-e, a Windows tűzfal nem blokkolja-e a `3000`-es portot, és a telefonon a Web Coach fejlécében látható IP-címet írtad-e be.
- **A sebesség / táv 0 marad tesztelés közben:** Beltéren gyenge vagy pontatlan a GPS-jel (`±45 m` feletti pontatlanságot a rendszer kiszűri). Menj ki nyílt ég alá, és tegyél meg legalább 5–10 métert séta/futás közben.
- **Böngészőben nem frissül a Web Coach felület:** Nyomj erős frissítést (`Ctrl + F5` vagy `Cmd + Shift + R`).
