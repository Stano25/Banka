"""Pripraví spoločnú SQLite databázu. Ukážky pridá iba do prázdnej banky."""
from contextlib import closing

from werkzeug.security import generate_password_hash

from db import PRIECINOK, get_connection


def napln_databazu():
    with closing(get_connection()) as db, db:
        db.executescript((PRIECINOK / "databaza.sql").read_text(encoding="utf-8"))
        db.execute("BEGIN IMMEDIATE")
        if db.execute("SELECT 1 FROM klienti LIMIT 1").fetchone():
            return
        osoby = [
            ("Admin", "Bankár", "operator@banka.sk", "admin123", "operator"),
            ("Eva", "Malá", "eva.mala@test.sk", "heslo2", "majitel"),
            ("Ján", "Novák", "jan.novak@test.sk", "heslo1", "majitel"),
        ]
        for meno, priezvisko, email, heslo, rola in osoby:
            db.execute("INSERT INTO klienti (meno, priezvisko, email, heslo, pristupove_prava) VALUES (?,?,?,?,?)",
                       (meno, priezvisko, email, generate_password_hash(heslo, method="pbkdf2:sha256:1000000"), rola))
        for email, narodenie, adresa, telefon, cislo, typ, suma, limit in [
            ("eva.mala@test.sk", "1998-06-14", "Hlavná 12, Žilina", "+421 900 111 222", "SK30000000000003", "BEZNY", 1250, 0),
            ("jan.novak@test.sk", "1989-10-25", "Lesná 5, Martin", "+421 900 333 444", "SK10000000000002", "MINUS", 380, 200),
        ]:
            majitel = db.execute("SELECT id FROM klienti WHERE email = ?", (email,)).fetchone()["id"]
            db.execute("INSERT INTO profily VALUES (?,?,?,?)", (majitel, narodenie, adresa, telefon))
            db.execute("INSERT INTO ucty VALUES (?,?,?,?,?,?,?)", (cislo, majitel, typ, suma, 1, limit, 12 if limit else 0))


if __name__ == "__main__":
    napln_databazu()
    print("Databáza banky je pripravená.")
