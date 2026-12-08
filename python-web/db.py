import sqlite3
from pathlib import Path

PRIECINOK = Path(__file__).resolve().parent
DATABAZA = PRIECINOK.parent / "sql-database" / "bank.db"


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
        "SELECT cislo_uctu FROM ucty WHERE cislo_uctu GLOB ? ORDER BY cislo_uctu", (vzor,)
    ):
        hodnota = int(cislo[2:])
        if hodnota > kandidat:
            break
        if hodnota == kandidat:
            kandidat += 1
    return f"SK{kandidat:014d}" if kandidat < 10**14 else ""
