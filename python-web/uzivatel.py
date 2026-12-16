from dataclasses import dataclass, field
from datetime import date
from hmac import compare_digest

from werkzeug.security import check_password_hash, generate_password_hash

METODA_HESLA = "pbkdf2:sha256:1000000"


@dataclass
class Klient:
    id: int | None
    meno: str
    priezvisko: str
    email: str
    rola: str
    datum_narodenia: date | None
    adresa: str | None
    telefon: str | None

    _hash_hesla: str | None = field(default=None, repr=False)

    def nastav_heslo(self, heslo):
        self._hash_hesla = generate_password_hash(heslo, method=METODA_HESLA)

    @property
    def hash_hesla(self):
        return self._hash_hesla

    def __str__(self):
        return f"{self.meno} {self.priezvisko} ({self.email})"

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


def prihlas(db, email, heslo):
    r = db.execute(
        "SELECT id, heslo FROM klienti WHERE email = ? COLLATE NOCASE",
        (email.strip().lower(),),
    ).fetchone()
    if not heslo or not r:
        platne = False
    elif r["heslo"].startswith(METODA_HESLA + "$"):
        platne = check_password_hash(r["heslo"], heslo)
    elif r["heslo"].startswith(("pbkdf2:", "scrypt:", "$2", "$argon2")):
        # Neznámy formát hashu nesmie fungovať ako samotné heslo.
        platne = False
    else:
        # Staršie účty vytvorené Javou prevedieme pri úspešnom prihlásení.
        platne = compare_digest(r["heslo"].encode(), heslo.encode())
        if platne:
            with db:
                db.execute(
                    "UPDATE klienti SET heslo=? WHERE id=? AND heslo=?",
                    (
                        generate_password_hash(heslo, method=METODA_HESLA),
                        r["id"],
                        r["heslo"],
                    ),
                )
    return r["id"] if platne else None
