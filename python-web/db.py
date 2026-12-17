import os
import sqlite3
from contextlib import closing
from pathlib import Path

PRIECINOK = Path(__file__).resolve().parent
SQL = PRIECINOK.parent / "sql-database"
DATABAZA = Path(os.getenv("BANKA_DB") or SQL / "bank.db").resolve()


def priprav_databazu():
    """Obe aplikácie čítajú tie isté SQL súbory a existujúce dáta ponechajú."""
    DATABAZA.parent.mkdir(parents=True, exist_ok=True)
    with closing(get_connection()) as db, db:
        # Zámok pred kontrolou prázdnej tabuľky chráni pred súbežným štartom.
        db.execute("BEGIN IMMEDIATE")
        vykonaj_skript(db, "databaza.sql")
        if not db.execute("SELECT 1 FROM klienti LIMIT 1").fetchone():
            vykonaj_skript(db, "demo.sql")


def vykonaj_skript(db, nazov):
    # executescript by pred spustením skriptu ukončil rozbehnutú transakciu.
    # complete_statement rozpozná aj bodkočiarku vo vnútri SQL reťazca.
    prikaz = ""
    for riadok in (SQL / nazov).read_text(encoding="utf-8").splitlines(keepends=True):
        prikaz += riadok
        if sqlite3.complete_statement(prikaz):
            db.execute(prikaz)
            prikaz = ""
    if prikaz.strip():
        db.execute(prikaz)


def get_connection():
    spojenie = sqlite3.connect(DATABAZA)
    spojenie.row_factory = sqlite3.Row
    spojenie.execute("PRAGMA foreign_keys = ON")
    return spojenie


def dalsie_cislo_uctu(spojenie):
    """Navrhne číslo v projektovom formáte SK a 14 číslic."""
    vzor = "SK" + "[0-9]" * 14
    posledne = spojenie.execute(
        "SELECT MAX(cislo_uctu) FROM ucty WHERE cislo_uctu GLOB ?", (vzor,)
    ).fetchone()[0]
    if posledne is None:
        return "SK10000000000001"
    if posledne != "SK99999999999999":
        return f"SK{int(posledne[2:]) + 1:014d}"

    # Pri obsadenom konci radu nájdeme prvé voľné číslo od začiatku.
    kandidat = 1
    for (cislo,) in spojenie.execute(
        "SELECT cislo_uctu FROM ucty WHERE cislo_uctu GLOB ? ORDER BY cislo_uctu",
        (vzor,),
    ):
        hodnota = int(cislo[2:])
        if hodnota > kandidat:
            break
        if hodnota == kandidat:
            kandidat += 1
    if kandidat >= 10**14:
        return ""
    return f"SK{kandidat:014d}"
