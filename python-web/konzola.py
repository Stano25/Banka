"""Konzolová skúška cez rovnaké formuláre, aké používa Flask."""

import os
import secrets
from contextlib import closing
from pathlib import Path
from tempfile import TemporaryDirectory


def over(podmienka, popis):
    if not podmienka:
        raise AssertionError(popis)
    print("[OK]", popis)


def skuska():
    from app import app
    from db import get_connection

    app.testing = True
    web = app.test_client()
    web.get("/")

    def posli(cesta, stav=200, **udaje):
        with web.session_transaction() as relacia:
            udaje["csrf"] = relacia["csrf"]
        udaje.setdefault("pokyn", secrets.token_hex(16))
        odpoved = web.post(cesta, data=udaje, follow_redirects=True)
        if odpoved.status_code != stav:
            raise AssertionError(
                f"{cesta} vrátila {odpoved.status_code}, očakávam {stav}"
            )
        return odpoved.get_data(as_text=True)

    def hodnota(sql, *parametre):
        with closing(get_connection()) as db:
            return db.execute(sql, parametre).fetchone()[0]

    cislo = "SK55555555555555"
    email = "test@test.sk"
    prihlasenie = {"email": "operator@banka.sk", "heslo": "admin123"}
    osoba = {
        "meno": "Tomáš",
        "priezvisko": "Test",
        "email": email,
        "heslo": "test123",
        "rola": "majitel",
    }

    def zostatok():
        return hodnota("SELECT zostatok FROM ucty WHERE cislo_uctu=?", cislo)

    def pohyb(suma, operacia="vyber", **udaje):
        return posli("/pohyb", ucet=cislo, operacia=operacia, suma=suma, **udaje)

    over(
        "nesprávne" in posli("/prihlasenie", email=prihlasenie["email"], heslo="zle"),
        "Chybné heslo",
    )
    over(
        "Bankové účty" in posli("/prihlasenie", **prihlasenie), "Prihlásenie operátora"
    )
    over("bol pridaný" in posli("/klienti/novy", **osoba), "Pridanie klienta")
    over("už používa" in posli("/klienti/novy", **osoba), "Duplicitný e-mail")
    id_klienta = hodnota("SELECT id FROM klienti WHERE email=?", email)
    profil = f"/uzivatel/{id_klienta}"
    over(
        "boli uložené" in posli(profil + "/uprava", **osoba, adresa="Hlavná 1"),
        "Úprava profilu",
    )
    ucet = {
        "majitel": id_klienta,
        "typ": "MINUS",
        "ucet": cislo,
        "zostatok": "100",
        "urok": "2",
        "limit": "50",
        "urok_minus": "10",
    }
    over("bol otvorený" in posli("/ucty/novy", **ucet), "Otvorenie účtu")
    over("obsadené" in posli("/ucty/novy", **ucet), "Duplicitné číslo účtu")
    detail = "/ucet/" + cislo
    over("boli uložené" in posli(detail + "/uprava", **ucet), "Úprava účtu")
    pohyb("1", stav=403)
    over(zostatok() == 100, "Operátor nemôže vybrať peniaze")
    posli("/odhlasenie")
    over(web.get(detail).status_code == 403, "Hosť nevidí účet")
    over("väčšia" in pohyb("-1", "vklad"), "Odmietnutie záporného vkladu")
    pokyn = secrets.token_hex(16)
    pohyb("10", "vklad", pokyn=pokyn)
    pohyb("10", "vklad", pokyn=pokyn)
    over(zostatok() == 110, "Vklad bez prihlásenia sa započítal iba raz")
    prehlad = posli("/prihlasenie", email=email, heslo=osoba["heslo"])
    over(
        cislo in prehlad and "SK30000000000003" not in prehlad,
        "Majiteľ vidí len svoj účet",
    )
    over(
        web.get("/ucet/SK30000000000003").status_code == 404,
        "Cudzí účet je neprístupný",
    )
    odpoved = posli("/pohyb", ucet="SK30000000000003", operacia="vklad", suma="2,50")
    over(
        "Vklad bol zaúčtovaný" in odpoved
        and "SK30000000000003" not in odpoved
        and hodnota("SELECT zostatok FROM ucty WHERE cislo_uctu=?", "SK30000000000003")
        == 1252.5,
        "Vklad na cudzí účet bez zobrazenia údajov",
    )
    pohyb("160")
    over(zostatok() == -50, "Výber presne do limitu (-50 €)")
    over("dostatok" in pohyb("0,01") and zostatok() == -50, "Prekročenie limitu o cent")
    posli("/urok", 403, ucet=cislo)
    over(zostatok() == -50, "Majiteľ nemôže pripísať úrok")
    posli("/odhlasenie")
    posli("/prihlasenie", **prihlasenie)
    posli("/urok", ucet=cislo)
    over(zostatok() == -55, "Úrok v mínuse 10 % (-55 €)")
    pohyb("155", "vklad")
    posli("/urok", ucet=cislo)
    over(zostatok() == 102, "Kladný úrok 2 % (102 €)")
    over(
        "potvrdenie" in posli(detail + "/zrusenie", potvrdenie="zle"),
        "Chybné potvrdenie účtu",
    )
    over(
        "bol zrušený" in posli(detail + "/zrusenie", potvrdenie=cislo), "Zrušenie účtu"
    )
    over(
        "potvrdenie" in posli(profil + "/zmazanie", potvrdenie="zle"),
        "Chybné potvrdenie klienta",
    )
    over(
        "boli zmazané" in posli(profil + "/zmazanie", potvrdenie=email),
        "Zmazanie klienta",
    )
    over(
        hodnota("SELECT COUNT(*) FROM historia WHERE klient=?", id_klienta) == 11,
        "História zmien zostala uložená",
    )


if __name__ == "__main__":
    with TemporaryDirectory() as priecinok:
        os.environ["BANKA_DB"] = str(Path(priecinok) / "skuska.db")
        skuska()
