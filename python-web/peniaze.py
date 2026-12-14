"""Peňažné operácie pre už otvorenú transakciu SQLite."""

from decimal import ROUND_HALF_UP, Decimal


def uloz_zostatok(db, ucet, suma):
    # SQLite má v pôvodnej schéme REAL. Výpočet robíme desatinne a do DB
    # vraciame centy iba v rozsahu, v ktorom ich REAL ešte vie rozlíšiť.
    hranica = Decimal(10**13) - Decimal("0.005")  # polovica centa sa zaokrúhli nahor
    if not suma.is_finite() or abs(suma) >= hranica:
        raise ValueError("Výsledný zostatok je mimo podporovaného rozsahu.")
    suma = suma.quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)
    db.execute("UPDATE ucty SET zostatok=? WHERE cislo_uctu=?", (str(suma), ucet))


def pripis_urok(db, cislo):
    sql = "SELECT cislo_uctu, zostatok, urok, urok_v_minuse FROM ucty"
    if cislo:
        ucty = db.execute(sql + " WHERE cislo_uctu=?", (cislo,)).fetchall()
    else:
        ucty = db.execute(sql).fetchall()
    for ucet in ucty:
        zostatok = Decimal(str(ucet["zostatok"]))
        sadzba = ucet["urok_v_minuse"] if zostatok < 0 else ucet["urok"]
        # Pri zápornom zostatku úrok zvýši dlh aj za hranicu limitu výberov.
        suma = zostatok * (1 + Decimal(str(sadzba or 0)) / 100)
        uloz_zostatok(db, ucet["cislo_uctu"], suma)
