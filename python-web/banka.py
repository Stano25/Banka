"""Zápisy modelu. Volajúci otvorí jednu transakciu pre celý formulár."""


def novy_pokyn(db, token):
    vlozene = db.execute(
        "INSERT INTO vykonane_pokyny VALUES (?) ON CONFLICT DO NOTHING", (token,)
    )
    return vlozene.rowcount == 1


def uloz_klienta(db, klient):
    osoba = klient.meno, klient.priezvisko, klient.email
    id_klienta = klient.id
    if id_klienta is None:
        zapis = db.execute(
            """INSERT INTO klienti (meno, priezvisko, email, heslo, pristupove_prava)
               VALUES (?, ?, ?, ?, ?)""",
            (*osoba, klient.hash_hesla, klient.rola),
        )
        id_klienta = zapis.lastrowid
    else:
        zapis = db.execute(
            "UPDATE klienti SET meno=?, priezvisko=?, email=? WHERE id=?",
            (*osoba, id_klienta),
        )
        if not zapis.rowcount:
            return None
    datum = klient.datum_narodenia
    db.execute(
        """INSERT INTO profily (id_klienta, datum_narodenia, adresa, telefon)
           VALUES (?, ?, ?, ?)
           ON CONFLICT(id_klienta) DO UPDATE SET datum_narodenia=excluded.datum_narodenia,
               adresa=excluded.adresa, telefon=excluded.telefon""",
        (
            id_klienta,
            datum.isoformat() if datum else None,
            klient.adresa,
            klient.telefon,
        ),
    )
    return id_klienta


def odstran_klienta(db, id_klienta):
    db.execute("DELETE FROM klienti WHERE id=?", (id_klienta,))


def uloz_ucet(db, cislo, majitel, typ, urok, limit, urok_minus, zaciatok=None):
    udaje = majitel, typ, str(urok), str(limit), str(urok_minus), cislo
    if zaciatok is None:
        db.execute(
            """UPDATE ucty SET id_majitela=?, typ_uctu=?, urok=?, limit_precerpania=?,
               urok_v_minuse=? WHERE cislo_uctu=?""",
            udaje,
        )
    else:
        db.execute(
            """INSERT INTO ucty (id_majitela, typ_uctu, urok, limit_precerpania,
               urok_v_minuse, cislo_uctu, zostatok) VALUES (?,?,?,?,?,?,?)""",
            (*udaje, str(zaciatok)),
        )


def odstran_ucet(db, cislo):
    return db.execute("DELETE FROM ucty WHERE cislo_uctu=?", (cislo,)).rowcount
