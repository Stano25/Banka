# Moja banka

Školský projekt má dve aplikácie nad jednou databázou SQLite. Web používa Python a Flask, desktop Javu a JavaFX. Môžeš spustiť iba jednu z nich alebo obe naraz. MySQL ani XAMPP nepotrebuješ.

## Rýchly štart

Príkazy začínajú v koreňovom priečinku `Banka`. Ak chceš spustiť obe aplikácie, otvor dva terminály. Na prvé stiahnutie závislostí potrebuješ internet.

| Časť | Čo potrebuješ |
| --- | --- |
| Web | Python 3.11 alebo novší s modulmi `venv` a `pip` |
| Desktop | JDK 21, Maven 3.9 a grafické prostredie. Na Linuxe aj GTK 3 a X11 alebo XWayland. |
| Dáta | Právo zapisovať do priečinka `sql-database`. Ovládače SQLite sú súčasťou Pythonu a závislostí Mavenu. |

### NixOS

V každom termináli najprv spusti nasledujúci príkaz. Súbor `shell.nix` pripraví JDK, Maven, Python a knižnice JavaFX. Potom použi príkazy pre Linux uvedené nižšie.

```bash
nix-shell
```

Ak Nix nenájde `<nixpkgs>`, môžeš vybrať konkrétny kanál príkazom `nix-shell -I nixpkgs=https://nixos.org/channels/nixos-26.05/nixexprs.tar.xz`.

### Web na Linuxe a macOS

```bash
cd python-web
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python app.py
```

### Web na Windows v PowerShelli

```powershell
cd python-web
py -3 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe app.py
```

Otvor [http://127.0.0.1:5000](http://127.0.0.1:5000). Server vypneš cez **Ctrl+C**. Pri ďalšom spustení v priečinku `python-web` stačí posledný príkaz. Pri prenose projektu na iný systém vytvor nové virtuálne prostredie.

### JavaFX na Windows, Linuxe a macOS

```bash
cd java-app
mvn clean javafx:run
```

Pri ďalšom spustení stačí `mvn javafx:run`. V IntelliJ IDEA otvor `java-app/pom.xml` ako projekt, vyber JDK 21 a v paneli Maven spusti **Plugins → javafx → javafx:run**. V termináli skontroluješ používané JDK príkazom `mvn -version`.

## Prihlásenie a ukážka

Prvá spustená aplikácia vytvorí chýbajúce tabuľky. Ak v banke ešte nie sú klienti, pridá nasledujúce fiktívne údaje. Existujúce heslá a zostatky sa pri štarte nemenia.

| Rola | E-mail | Ukážkové heslo | Účet |
| --- | --- | --- | --- |
| Operátor | `operator@banka.sk` | `admin123` | Správa banky |
| Majiteľ | `eva.mala@test.sk` | `heslo2` | `SK30000000000003` · bežný |
| Majiteľ | `jan.novak@test.sk` | `heslo1` | `SK10000000000002` · s prečerpaním |

1. Prihlás sa v Jave ako operátor. Otvor **Klienti**, vyhľadaj Evu a klikni na jej meno alebo dvakrát na riadok.
2. V prehliadači bez prihlásenia vlož na Evin účet napríklad `2,50` €. Verejný formulár nezobrazuje zostatok.
3. V Jave klikni na **Účty** a otvor Evin účet. Po obnovení uvidíš nový zostatok.
4. Na webe sa prihlás ako Eva. Môžeš vyberať iba zo svojich účtov. Operátor vidí všetky účty, výber vykonať nemôže.

### Pravidlá v oboch aplikáciách

- Operátor môže pridať, filtrovať, vyhľadať, zoradiť a upraviť klientov. Úprava profilu nemení rolu ani heslo. Vek sa počíta z voliteľného dátumu narodenia.
- Zmazanie klienta vyžaduje jeho e-mail a zmaže aj jeho profil a účty. Operátor nemôže zmazať sám seba.
- Operátor otvára a upravuje účty, mení majiteľa, typ, sadzby a limit. Zostatok sa po otvorení mení iba pohybmi a úročením. Zrušenie účtu treba potvrdiť jeho číslom.
- Bežný účet nesmie ísť do mínusu. Pri účte s prečerpaním smie majiteľ vybrať najviac do dohodnutého limitu. Záporný zostatok bráni zmene na bežný účet.
- Operátor pripisuje úrok ručne jednému účtu alebo všetkým. Sadzba platí pre jedno pripísanie. Pri zápornom zostatku úrok v mínuse zvyšuje dlh aj nad limit výberu.
- Čísla zadávaj bez medzier, najviac s desiatimi číslicami pred desatinnou čiarkou a dvoma po nej. Funguje aj bodka. Návrh čísla účtu používa `SK` a 14 číslic. Ide o školský formát.

## Spoločná databáza

Predvolený súbor je `sql-database/bank.db`. Oba programy používajú `sql-database/databaza.sql` a `sql-database/demo.sql`. Maven pri zostavení skopíruje oba SQL súbory medzi zdroje aplikácie. Ak chceš pripraviť databázu samostatne, v priečinku `python-web` spusti rovnakým Pythonom ako web súbor `naplnenie.py`.

**Na experimenty použi samostatný súbor.** V oboch termináloch nastav z koreňa projektu rovnakú absolútnu cestu ešte pred spustením aplikácií.

Linux a macOS

```bash
export BANKA_DB="$PWD/sql-database/skuska.db"
```

Windows PowerShell

```powershell
$env:BANKA_DB = Join-Path $PWD "sql-database\skuska.db"
```

Po zatvorení terminálov sa v novom prostredí znova použije predvolená cesta. Java podporuje aj vlastnosť JVM `-Dbanka.db=...`, ktorá má prednosť pred premennou prostredia. Na webe môžeš nastaviť `BANKA_SECRET_KEY`. Bez nej po reštarte zaniknú prihlásenia.

Súbor `bank.db` je v tomto repozitári už sledovaný Gitom. Pravidlá v `.gitignore` chránia nové databázy a dočasné súbory. Pri odovzdaní skontroluj cez `git status`, či nepridávaš lokálne dáta. Používaj iba fiktívne údaje. Pred zálohou zatvor obe aplikácie a skopíruj súbor databázy.

## Ako je kód rozdelený

| Úloha | Java | Python |
| --- | --- | --- |
| Spojenie a schéma | `db/Databaza.java` | `db.py` |
| Načítanie a zápis | `db/KlientDao.java`, `db/UcetDao.java` cez JDBC | `uzivatel.py`, parametrizované dotazy v `app.py` |
| Modely a pravidlá | `model/`, `service/BankaService.java` | `uzivatel.py`, `app.py`, `peniaze.py` |
| Navigácia a zobrazenie | `ui/MojaBankaApp.java`, triedy `*View`, JavaFX CSS | trasy vo Flasku, Jinja v `templates/`, `static/style.css` |

Java zdroje sú v `java-app/src/main/java/sk/mojabanka/`. Rozhranie sa skladá priamo v Jave. Príklady z prezentácií používajú FXML, tu rovnakú úlohu plnia triedy obrazoviek. SQL dotazy používajú parametre a zoradenie povoľuje iba známe stĺpce. Model klienta neobsahuje heslo. Oba programy overujú rovnaký formát PBKDF2-SHA256.

Pohyb a jeho jednorazový token sa zapisujú v jednej transakcii. Ak výber zlyhá, neuloží sa ani token. Sumy počíta Java cez `BigDecimal` a Python cez `Decimal`. Pri zápise sa zaokrúhlia na centy, polovica centa smerom od nuly. Pôvodná schéma používa `REAL`, preto musí byť absolútna hodnota výsledného zostatku menšia ako 10 biliónov eur. Projekt je určený na výučbu.

## Testy

Testy používajú vlastné dočasné databázy a nepotrebujú otvorenú aplikáciu. Každý blok začni z koreňa projektu po príprave príslušného prostredia.

**Java** overí servisnú vrstvu aj bez displeja.

```bash
cd java-app
mvn test
```

**Flask na Linuxe a macOS**

```bash
cd python-web
.venv/bin/python -m unittest -v
```

**Flask na Windows**

```powershell
cd python-web
.\.venv\Scripts\python.exe -m unittest -v
```

## Keď sa spustenie nepodarí

| Problém | Čo skontrolovať |
| --- | --- |
| `No module named flask` | Spúšťaj Python z `.venv` a v tom istom prostredí nainštaluj `requirements.txt`. |
| Port 5000 je obsadený | V priečinku `python-web` nahraď `app.py` v štartovacom príkaze za `-m flask --app app run --port 5001` a otvor [port 5001](http://127.0.0.1:5001). |
| `JavaFX runtime components are missing` | Spusti `mvn clean javafx:run` z priečinka s `pom.xml`. |
| `Unable to open DISPLAY` | Spusti desktop z grafickej relácie. Na NixOS použi priložený `shell.nix` a skontroluj XWayland. |
| V oboch aplikáciách sú iné údaje | Skontroluj `BANKA_DB`, obnov prehľad a over, či nepoužívaš dve kópie projektu. |
| SQLite hlási zamknutú databázu | Dokonči alebo zruš otvorenú transakciu v externom editore SQLite a zopakuj operáciu. |
