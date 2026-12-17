# Moja banka

Web vo Flasku a desktop v JavaFX používajú rovnaký súbor SQLite. Každú aplikáciu môžeme spustiť aj samostatne.

## Rýchle príkazy

Všetky príkazy spúšťame z **hlavného priečinka**, kde sú vedľa seba `python-web`, `java-app` a `sql-database`. Na NixOS najprv v každom termináli spustíme `nix-shell`. Pri prvom spustení treba [pripraviť Python](#príprava).

| Čo spustiť | Linux / macOS | Windows PowerShell |
| --- | --- | --- |
| **Testy Flasku** | `python-web/.venv/bin/python python-web/konzola.py` | `.\python-web\.venv\Scripts\python.exe python-web\konzola.py` |
| **Testy Javy** | `mvn -f java-app/pom.xml -Pkonzola clean javafx:run` | `mvn -f java-app/pom.xml -Pkonzola clean javafx:run` |
| Web | `python-web/.venv/bin/python python-web/app.py` | `.\python-web\.venv\Scripts\python.exe python-web\app.py` |
| JavaFX | `mvn -f java-app/pom.xml javafx:run` | `mvn -f java-app/pom.xml javafx:run` |

Web otvoríme na [127.0.0.1:5000](http://127.0.0.1:5000) a vypneme cez **Ctrl+C**. Ak chceme ukázať obe aplikácie naraz, použijeme dva terminály. Na ukážku so sumami z dokumentácie [nastavíme novú databázu](#ukážka-na-obhajobe) ešte pred spustením.

## Čo sledujeme pri testoch

Oba testy si vytvoria vlastnú dočasnú databázu a po skončení ju zmažú. **Web ani okno JavaFX nemusia bežať.** Testy môžeme opakovať bez zmeny údajov v `bank.db`.

- **Flask** – [konzola.py](python-web/konzola.py) cez `app.test_client()` odosiela formuláre a kontroluje odpovede aj údaje v SQLite. Pri úspechu vypíše 25 riadkov `[OK]` a skončí správou `[OK] História zmien zostala uložená`.
- **Java** – profil `-Pkonzola` spustí [Konzola.java](java-app/src/main/java/sk/mojabanka/Konzola.java) namiesto grafického okna. Skúša metódy `BankaService` a prácu s databázou. Čakáme 25 riadkov `[OK]`, posledný je `[OK] Zmazanie klienta`, potom `BUILD SUCCESS`. Samotné `mvn test` túto triedu nespustí.

**Prečo je pri chybnom hesle „OK“?** Test očakáva, že banka prihlásenie odmietne. Ak sa kontrola nepodarí, hľadáme prvý `AssertionError` alebo príčinu výnimky vo výpise.

### Ako v oboch testoch vyjde 102 €

| Operácia na skúšobnom účte | Zostatok |
| --- | ---: |
| Otvoríme účet s limitom prečerpania 50 € | 100 € |
| Dvakrát odošleme vklad 10 € s tým istým kódom pokynu | 110 € |
| Vyberieme 160 € | −50 € |
| Pokúsime sa vybrať ešte 0,01 €. Banka výber zamietne | −50 € |
| Operátor pripíše 10 % úrok z dlhu | −55 € |
| Vložíme 155 € | 100 € |
| Operátor pripíše 2 % úrok | **102 €** |

## Príprava

Potrebujeme Python 3.11+ s `venv` a `pip`, pre Javu JDK 21 a Maven 3.9+. Pri prvom stiahnutí knižníc potrebujeme internet. Maven si stiahne JavaFX vrátane modulu `javafx-fxml` a ovládač SQLite. MySQL ani XAMPP netreba.

**Linux / macOS**

```bash
python3 -m venv python-web/.venv
python-web/.venv/bin/python -m pip install -r python-web/requirements.txt
```

**Windows PowerShell**

```powershell
py -3 -m venv python-web\.venv
.\python-web\.venv\Scripts\python.exe -m pip install -r python-web\requirements.txt
```

Na **NixOS** je [shell.nix](shell.nix) v repozitári. Pripraví aj knižnice GTK a X11 pre JavaFX. Ak Nix nenájde `<nixpkgs>`, dá sa použiť `nix-shell -I nixpkgs=https://nixos.org/channels/nixos-26.05/nixexprs.tar.xz`.

## Ukážka na obhajobe

Ak už existuje `sql-database/bank.db`, sumy sa môžu líšiť. V rozbalenom ZIP-e sa databáza vytvorí pri prvom spustení. Schéma je v [databaza.sql](sql-database/databaza.sql). Ak je tabuľka `klienti` prázdna, aplikácia doplní údaje z [demo.sql](sql-database/demo.sql).

Na čistú ukážku nastavíme **v oboch termináloch** rovnaký, zatiaľ neexistujúci súbor. Potom spustíme web a JavaFX podľa tabuľky hore.

| Systém | Príkaz z hlavného priečinka |
| --- | --- |
| Linux / macOS | `export BANKA_DB="$PWD/sql-database/ukazka.db"` |
| Windows PowerShell | `$env:BANKA_DB = Join-Path $PWD "sql-database\ukazka.db"` |

Pri opakovaní od začiatku zvolíme v oboch príkazoch nový názov, napríklad `ukazka2.db`. Po zatvorení terminálov sa v nových opäť použije predvolená databáza. V repozitári Git sleduje aj `bank.db`, preto pred commitom skontrolujeme `git status`.

| Kto | E-mail | Heslo | Číslo účtu | Na začiatku |
| --- | --- | --- | --- | ---: |
| Operátor | `operator@banka.sk` | `admin123` | Spravuje klientov a účty | — |
| Eva Malá | `eva.mala@test.sk` | `heslo2` | `SK30000000000003` | 1 250 € |
| Ján Novák | `jan.novak@test.sk` | `heslo1` | `SK10000000000002` | 380 € |

1. **Web bez prihlásenia.** Na Evin účet vložíme `2,50` €. Hosť vidí potvrdenie, zostatok zostane skrytý.
2. **Java ako Eva.** V prehľade uvidíme iba jej účet so sumou **1 252,50 €**. Odhlásime sa.
3. **Java ako Ján.** Vyberieme `580` €. Ostane **−200 €**. Ďalší výber `0,01` € už prekračuje limit.
4. **Web ako operátor.** Otvoríme Jánov účet a klikneme na **Úročenie účtu → Pripísať úrok**. V Jave klikneme na **Účty → Obnoviť**. Uvidíme **−224 €**, lebo 12 % z dlhu 200 € je 24 €. Limit platí pre výbery, úrok môže dlh zvýšiť aj nad limit.

## Úprava okien v Scene Builderi

V Scene Builderi otvoríme cez **File → Open** súbor z priečinka [resources/sk/mojabanka/ui](java-app/src/main/resources/sk/mojabanka/ui/). Napríklad v `klienti.fxml` môžeme zmeniť šírku stĺpcov alebo rozloženie filtra. Súbor uložíme a znova spustíme aplikáciu cez `mvn -f java-app/pom.xml javafx:run`. Na samotné spustenie Scene Builder nepotrebujeme.

| Časť aplikácie | Súbor s rozložením | Trieda v balíku `sk.mojabanka.ui` |
| --- | --- | --- |
| Hlavné okno a prepínanie stránok | `hlavne-okno.fxml` | `HlavneOknoController` |
| Prihlásenie | `prihlasenie.fxml` | `PrihlasenieController` |
| Zoznam a detail klienta | `klienti.fxml`, `klient.fxml` | `KlientiController`, `KlientController` |
| Zoznam a detail účtu | `ucty.fxml`, `ucet.fxml` | `UctyController`, `UcetController` |
| Pridanie a úprava klienta alebo účtu | `novy-klient.fxml`, `novy-ucet.fxml` | `NovyKlientController`, `NovyUcetController` |
| Spoločná tabuľka účtov | `tabulka-uctov.fxml` | `TabulkaUctovController` |
| Vklad a výber | `pohyb.fxml` | `PohybController` |

Trieda `MojaBankaApp` načíta hlavné okno cez `FXMLLoader`. Obsah sa doplní po spustení podľa prihláseného používateľa. Pri úprave necháme názvy `fx:id` a `onAction` zhodné s poľami a metódami v príslušnej triede. Napríklad tlačidlo **Obnoviť** v zozname klientov volá cez `onAction="#obnov"` metódu `obnov()`. Tá znovu načíta klientov z databázy. Pri písaní do vyhľadávania sa len filtruje už načítaný zoznam.

## Kde to ukázať v kóde

Java súbory sú v [sk/mojabanka](java-app/src/main/java/sk/mojabanka/), Python v [python-web](python-web/).

| Otázka | Flask | JavaFX |
| --- | --- | --- |
| Kde je model (M)? | `uzivatel.py` obsahuje triedu `Klient`, `peniaze.py` triedy `Ucet` a `UcetDoMinusu`. | Triedy v `model/` počítajú zostatok a kontrolujú výber. |
| Čo vidí používateľ (V)? | Šablóna `templates/ucet.html` a štýly v `static/style.css`. | `ucet.fxml` obsahuje detail účtu a cez `fx:include` vkladá formulár `pohyb.fxml`. |
| Kto spracuje výber (C)? | `pohyb()` v `app.py` prijme `POST /pohyb` a zavolá `model.vyber()`. | `onAction="#vyber"` spustí `PohybController.vyber()`. Ten zavolá `BankaService.vyber()`. |
| Kde sa uloží zostatok a história? | `Ucet.uloz_pohyb()` v `peniaze.py` | `UcetDao.zapisPohyb()` v `db/UcetDao.java` |

- **Kto môže vybrať peniaze?** Iba majiteľ vlastného účtu. Kontroluje sa rola aj ID majiteľa. Operátor môže spravovať účty a pripisovať úroky.
- **Kde je dedičnosť a polymorfizmus?** `UcetDoMinusu` dedí od `Ucet` a prepisuje `sadzba()`. Pri zápornom zostatku vráti úrok z dlhu. Výpočet úroku volá rovnakú metódu pre oba typy účtov.
- **Prečo sa vklad nezapočíta dvakrát?** Tabuľka `vykonane_pokyny` má token ako primárny kľúč. Druhé odoslanie rovnakého tokenu sa preskočí. Dva samostatné vklady rovnakej sumy majú rozdielne tokeny.
- **Načo je transakcia?** Token, história aj nový zostatok sa uložia spolu. Pri chybe sa všetky tri zmeny vrátia späť. Java používa `commit()` a `rollback()`, Flask pri pohybe používa `with g.db:`.
- **Čo sa zmaže spolu s klientom?** Cez `ON DELETE CASCADE` jeho profil aj účty. História zostáva. Zmeny klientov a účtov zapisujú SQL triggery, pohyby zapisuje aplikácia.
- **Ako obe aplikácie overia rovnaké heslo?** `uzivatel.py` a `db/Hesla.java` používajú rovnaký formát hashov PBKDF2-SHA256.

## Keď niečo nejde

| Problém | Čo skontrolovať |
| --- | --- |
| `No module named flask` | Zopakujeme inštaláciu cez Python z `.venv` a tým istým Pythonom spustíme web alebo test. |
| Port 5000 je obsadený | V príkaze na web nahradíme `python-web/app.py` za `-m flask --app python-web/app.py run --port 5001` a otvoríme [port 5001](http://127.0.0.1:5001). |
| `mvn` sa nenašiel alebo Java hlási nesprávnu verziu | Cez `mvn -version` skontrolujeme JDK. Na NixOS otvoríme `nix-shell`, na Windows skontrolujeme `JAVA_HOME` a Maven v `PATH`. |
| `Unable to open DISPLAY` | Okno JavaFX potrebuje grafickú reláciu, na Linuxe GTK 3 a X11 alebo XWayland. Na konzolové testy použijeme `-Pkonzola`. |
| Každá aplikácia ukazuje inú sumu | Obnovíme prehľad a skontrolujeme, či obe používajú rovnakú cestu `BANKA_DB`. |
