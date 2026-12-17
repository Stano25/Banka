"""Model účtu a zápis pohybov v otvorenej transakcii SQLite."""

from decimal import ROUND_HALF_UP, Decimal


class Ucet:
    def __init__(self, cislo_uctu, id_majitela, zostatok, urok):
        self.cislo_uctu = cislo_uctu
        self.id_majitela = id_majitela
        self._zostatok = Decimal(str(zostatok))
        self.urok = Decimal(str(urok))

    @property
    def zostatok(self):
        return self._zostatok

    def __str__(self):
        return f"{self.cislo_uctu} ({type(self).__name__}) {self.zostatok:.2f} €"

    @staticmethod
    def z_riadku(r):
        udaje = r["cislo_uctu"], r["id_majitela"], r["zostatok"], r["urok"]
        if r["typ_uctu"] == "MINUS":
            return UcetDoMinusu(*udaje, r["limit_precerpania"], r["urok_v_minuse"])
        return Ucet(*udaje)

    def minimum(self):
        return Decimal(0)

    def sadzba(self):
        return self.urok

    def _nastav_zostatok(self, suma):
        # V SQLite používame REAL. Pri príliš veľkých číslach by sa strácali centy.
        if not suma.is_finite() or abs(suma) >= Decimal("9999999999999.995"):
            raise ValueError("Výsledný zostatok je mimo podporovaného rozsahu.")
        self._zostatok = suma.quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)

    @staticmethod
    def _over_sumu(suma):
        if not suma.is_finite() or suma <= 0:
            raise ValueError("Suma musí byť väčšia ako nula.")
        if suma >= 10**10 or suma.as_tuple().exponent < -2:
            raise ValueError("Skontrolujte veľkosť sumy a počet desatinných miest.")

    def vklad(self, suma):
        self._over_sumu(suma)
        self._nastav_zostatok(self.zostatok + suma)

    def vyber(self, klient, suma):
        if not klient or klient.rola != "majitel" or klient.id != self.id_majitela:
            raise PermissionError("Výber môže vykonať iba majiteľ účtu.")
        self._over_sumu(suma)
        novy = self.zostatok - suma
        if novy < self.minimum():
            raise ValueError("Na účte nie je dostatok disponibilných prostriedkov.")
        self._nastav_zostatok(novy)

    def zapocitaj_urok(self):
        self._nastav_zostatok(self.zostatok * (1 + self.sadzba() / 100))

    def uloz_pohyb(self, db, operacia):
        db.execute(
            """INSERT INTO historia(operacia, klient, ucet, pred, po)
               SELECT ?, id_majitela, cislo_uctu, zostatok, ? FROM ucty WHERE cislo_uctu=?""",
            (operacia, str(self.zostatok), self.cislo_uctu),
        )
        db.execute(
            "UPDATE ucty SET zostatok=? WHERE cislo_uctu=?",
            (str(self.zostatok), self.cislo_uctu),
        )


class UcetDoMinusu(Ucet):
    def __init__(self, cislo, majitel, zostatok, urok, limit, urok_minus):
        super().__init__(cislo, majitel, zostatok, urok)
        self.limit_precerpania = Decimal(str(limit or 0))
        self.urok_v_minuse = Decimal(str(urok_minus or 0))

    def minimum(self):
        return -self.limit_precerpania

    def sadzba(self):
        if self.zostatok < 0:
            return self.urok_v_minuse
        return super().sadzba()


def pripis_urok(db, cislo):
    sql = "SELECT * FROM ucty"
    if cislo:
        riadky = db.execute(sql + " WHERE cislo_uctu=?", (cislo,)).fetchall()
    else:
        riadky = db.execute(sql).fetchall()
    for r in riadky:
        ucet = Ucet.z_riadku(r)
        ucet.zapocitaj_urok()
        ucet.uloz_pohyb(db, "úrok")
