"""HTTP testy nad samostatnými databázami. Spustenie cez python -m unittest."""

import secrets
import unittest
from contextlib import closing
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

import db


class BankaTest(unittest.TestCase):
    def setUp(self):
        adresar = TemporaryDirectory()
        self.addCleanup(adresar.cleanup)
        cesta = Path(adresar.name) / "banka s medzerou" / "test.db"
        nahrada = patch.object(db, "DATABAZA", cesta)
        nahrada.start()
        self.addCleanup(nahrada.stop)
        # Import vytvára schému, preto ho robíme až po nastavení testovacej cesty.
        from app import app

        db.priprav_databazu()
        app.testing = True
        self.web = app.test_client()
        self.web.get("/")

    def hodnota(self, sql, *parametre):
        with closing(db.get_connection()) as spojenie:
            return spojenie.execute(sql, parametre).fetchone()[0]

    def post(self, url, **data):
        with self.web.session_transaction() as session:
            data["csrf"] = session["csrf"]
        data.setdefault("pokyn", secrets.token_hex(16))
        return self.web.post(url, data=data, follow_redirects=True)

    def prihlas(self, email="operator@banka.sk", heslo="admin123"):
        odpoved = self.post("/prihlasenie", email=email, heslo=heslo)
        self.assertIn("Odhlásiť sa", odpoved.text)

    def test_verejny_vklad(self):
        udaje = {
            "ucet": "SK30000000000003",
            "operacia": "vklad",
            "suma": "2,05",
            "pokyn": "a" * 32,
        }
        self.assertEqual(self.web.post("/pohyb", data=udaje).status_code, 400)
        self.assertIn("zaúčtovaný", self.post("/pohyb", **udaje).text)
        self.assertIn("už bol spracovaný", self.post("/pohyb", **udaje).text)
        db.priprav_databazu()
        self.assertEqual(
            self.hodnota("SELECT zostatok FROM ucty WHERE cislo_uctu=?", udaje["ucet"]),
            1252.05,
        )
        self.assertEqual(self.web.get("/ucet/" + udaje["ucet"]).status_code, 403)
        self.assertEqual(
            self.post("/pohyb", operacia="vyber", suma="1").status_code, 403
        )

    def test_majitel(self):
        self.prihlas("JAN.NOVAK@test.sk", "heslo1")
        self.assertEqual(self.web.get("/klienti").status_code, 403)
        self.assertEqual(self.web.get("/ucet/SK30000000000003").status_code, 404)
        self.assertEqual(self.post("/urok", rozsah="vsetky").status_code, 403)
        u = "SK10000000000002"
        token = secrets.token_hex(16)
        for suma in ("NaN", "1.001", "-1", "580,01"):
            self.assertIn(
                "chyba",
                self.post(
                    "/pohyb", operacia="vyber", ucet=u, suma=suma, pokyn=token
                ).text,
            )
        self.assertIn(
            "zaúčtovaný",
            self.post("/pohyb", operacia="vyber", ucet=u, suma="580", pokyn=token).text,
        )
        self.assertEqual(
            self.hodnota("SELECT zostatok FROM ucty WHERE cislo_uctu=?", u), -200
        )
        self.assertEqual(self.post("/odhlasenie").status_code, 200)
        self.assertEqual(self.web.get("/ucet/" + u).status_code, 403)

    def test_profily(self):
        self.prihlas()
        for url in (
            "/klienti",
            "/klienti/novy",
            "/uzivatel/2/uprava",
            "/ucty/novy",
            "/ucet/SK30000000000003/uprava",
        ):
            self.assertEqual(self.web.get(url).status_code, 200)
        self.assertNotIn("pbkdf2", self.web.get("/klienti").text)
        self.assertIn("Ján", self.web.get("/rola/majitel?hladat=JÁN&zorad=vek").text)
        self.assertNotIn("Eva", self.web.get("/rola/operator").text)
        udaje = {
            "meno": "Test",
            "priezvisko": "Profil",
            "email": "test@test.sk",
            "datum": "2000-02-29",
        }
        odpoved = self.post("/klienti/novy", **udaje, rola="majitel", heslo="žltý")
        self.assertIn("Klient bol pridaný", odpoved.text)
        ident = self.hodnota("SELECT id FROM klienti WHERE email=?", udaje["email"])
        url = f"/uzivatel/{ident}"
        udaje.update(email="novy@test.sk", adresa="Prešov", datum="")
        self.assertIn(
            "Prešov", self.post(url + "/uprava", **udaje, rola="operator").text
        )
        self.assertEqual(
            self.hodnota("SELECT pristupove_prava FROM klienti WHERE id=?", ident),
            "majitel",
        )
        self.assertEqual(
            self.post(
                "/uzivatel/1/zmazanie", potvrdenie="operator@banka.sk"
            ).status_code,
            403,
        )
        self.assertIn(
            "Na potvrdenie", self.post(url + "/zmazanie", potvrdenie="zle").text
        )
        self.post(
            "/ucty/novy",
            majitel=ident,
            ucet="TEST",
            zostatok="1",
            typ="BEZNY",
            urok="0",
        )
        self.assertEqual(self.web.get("/ucet/TEST").status_code, 200)
        self.post(url + "/zmazanie", potvrdenie=udaje["email"])
        self.assertEqual(self.web.get(url).status_code, 404)
        self.assertEqual(self.web.get("/ucet/TEST").status_code, 404)
        self.assertEqual(
            self.hodnota("SELECT count(*) FROM profily WHERE id_klienta=?", ident), 0
        )

    def test_ucty(self):
        self.prihlas()
        ucet = {
            "majitel": "2",
            "ucet": "TEST",
            "zostatok": "1",
            "typ": "BEZNY",
            "urok": "0,5",
        }
        self.assertIn("otvorený", self.post("/ucty/novy", **ucet).text)
        self.assertIn("obsadené", self.post("/ucty/novy", **ucet).text)
        self.assertEqual(
            self.post("/pohyb", operacia="vyber", ucet="TEST", suma="1").status_code,
            403,
        )
        self.post("/urok", rozsah="vsetky")
        self.assertEqual(
            self.hodnota("SELECT zostatok FROM ucty WHERE cislo_uctu='TEST'"), 1.01
        )
        ucet.update(
            typ="MINUS", majitel="3", limit="200", urok_minus="10", zostatok="500"
        )
        self.assertIn("Ján Novák", self.post("/ucet/TEST/uprava", **ucet).text)
        self.assertEqual(
            self.hodnota("SELECT zostatok FROM ucty WHERE cislo_uctu='TEST'"), 1.01
        )
        self.post("/ucet/TEST/zrusenie", potvrdenie="TEST")
        self.assertEqual(self.web.get("/ucet/TEST").status_code, 404)

    def test_neuspesne_hromadne_urocenie(self):
        self.prihlas()
        self.post(
            "/ucty/novy",
            majitel="2",
            ucet="ZZZ",
            typ="BEZNY",
            zostatok="9999999999",
            urok="9999999999",
        )
        token = secrets.token_hex(16)
        self.assertIn(
            "mimo podporovaného rozsahu",
            self.post("/urok", rozsah="vsetky", pokyn=token).text,
        )
        self.assertEqual(
            self.hodnota(
                "SELECT zostatok FROM ucty WHERE cislo_uctu='SK30000000000003'"
            ),
            1250,
        )
        self.assertEqual(
            self.hodnota("SELECT count(*) FROM vykonane_pokyny WHERE token=?", token), 0
        )
