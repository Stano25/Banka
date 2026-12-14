# Moja banka – JavaFX aplikácia

Desktopový klient k Python webu. Používa **tú istú SQLite databázu** (`sql-database/bank.db`)
a rovnaké pravidlá, takže sa dá striedavo pracovať vo webe aj v JavaFX.

## Spustenie

```bash
# 1. (len raz) pripraviť databázu – vytvorí tabuľky a ukážkové dáta
cd python-web && python naplnenie.py

# 2. JavaFX aplikácia (JDK 17+, Maven)
cd ../java-app
mvn javafx:run
```

Súbor databázy sa hľadá ako `sql-database/bank.db` v aktuálnom priečinku a jeho rodičoch.
Inú cestu zadáte cez `-Dbanka.db=/cesta/bank.db` alebo premennú prostredia `BANKA_DB`.
Ukážkové prihlásenie: `operator@banka.sk` / `admin123`, `eva.mala@test.sk` / `heslo2`, `jan.novak@test.sk` / `heslo1`.

## Čo aplikácia zdieľa s webom

| Oblasť | Pravidlo |
|---|---|
| Heslá | `pbkdf2:sha256:1000000$sol$hex` (Werkzeug) – hash z Javy overí web a naopak; staré heslá v čistom texte sa pri prihlásení prevedú na hash |
| Prihlásenie | e-mail bez ohľadu na veľkosť písmen |
| Vklad | môže ho urobiť ktokoľvek, aj bez prihlásenia |
| Výber | iba majiteľ vlastného účtu; nesmie prekročiť zostatok (resp. limit prečerpania) |
| Operátor | vidí všetky účty a klientov, otvára/ruší účty, pridáva klientov, pripisuje úrok (jednému aj všetkým); nevyberá |
| Zostatky | počítajú sa v SQL s `ROUND(…, 2)` rovnako ako vo webe |
| Pokyny | každé odoslanie má token v tabuľke `vykonane_pokyny` – dvojklik nezaúčtuje operáciu dvakrát |
| Klienti | zoradenie podľa ID/mena/priezviska/e-mailu/roly/veku, filter podľa roly, profil (dátum narodenia, adresa, telefón) |
| Čísla účtov | návrh ďalšieho voľného `SK` + 14 číslic |

## Štruktúra

- `db/` – pripojenie (`Databaza`), hashovanie hesiel (`Hesla`)
- `model/` – `Klient`, `Ucet`, `Rola`, `TypUctu`
- `service/BankaService` – všetka logika a SQL (UI do databázy nesiaha)
- `ui/` – JavaFX obrazovky (`MojaBankaApp` + jedna trieda na obrazovku), `style.css` zladené s webom
- `console/OverenieSluzby` – konzolový test servisnej vrstvy (spúšťať nad KOPIOU databázy):
  `java -Dbanka.db=/tmp/kopia.db -cp target/classes:<sqlite-jdbc.jar> sk.mojabanka.console.OverenieSluzby`
