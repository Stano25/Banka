from dataclasses import dataclass
from datetime import date


@dataclass
class Klient:
    id: int
    meno: str
    priezvisko: str
    email: str
    rola: str
    datum_narodenia: date | None
    adresa: str | None
    telefon: str | None

    @classmethod
    def z_riadku(cls, r):
        datum = (
            date.fromisoformat(r["datum_narodenia"]) if r["datum_narodenia"] else None
        )
        return cls(
            r["id"],
            r["meno"],
            r["priezvisko"],
            r["email"],
            r["pristupove_prava"],
            datum,
            r["adresa"],
            r["telefon"],
        )

    def vek(self):
        datum = self.datum_narodenia
        if datum:
            dnes = date.today()
            return (
                dnes.year
                - datum.year
                - ((dnes.month, dnes.day) < (datum.month, datum.day))
            )


KLIENTI_SQL = """
    SELECT k.id, k.meno, k.priezvisko, k.email, k.pristupove_prava,
           p.datum_narodenia, p.adresa, p.telefon
    FROM klienti k LEFT JOIN profily p ON p.id_klienta = k.id
"""


def najdi_klienta(db, id):
    r = db.execute(KLIENTI_SQL + " WHERE k.id = ?", (id,)).fetchone()
    return Klient.z_riadku(r) if r else None
