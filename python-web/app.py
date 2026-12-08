import os
import re
import secrets
import sqlite3
from datetime import date
from decimal import Decimal
from functools import wraps
from hmac import compare_digest

from flask import Flask, abort, flash, g, redirect, render_template, request, session, url_for
from werkzeug.security import check_password_hash, generate_password_hash

from db import dalsie_cislo_uctu, get_connection
from uzivatel import KLIENTI_SQL, Klient, najdi_klienta

app = Flask(__name__)
app.config.update(SECRET_KEY=os.getenv("BANKA_SECRET_KEY") or secrets.token_hex(32),
                  SESSION_COOKIE_SAMESITE="Lax", MAX_CONTENT_LENGTH=16384)
ROLY = {"majitel": "Majiteľ", "operator": "Operátor"}
TYPY = {"BEZNY": "Bežný účet", "MINUS": "Účet s prečerpaním"}
UCTY_SQL = """
    SELECT u.*, k.meno, k.priezvisko FROM ucty u
    JOIN klienti k ON k.id = u.id_majitela
"""
METODA_HESLA = "pbkdf2:sha256:1000000"


@app.before_request
def otvor_spojenie():
    if request.endpoint == "static":
        return
    if "csrf" not in session:
        session["csrf"] = secrets.token_hex(24)
    if request.method == "POST" and not compare_digest(
        session["csrf"].encode(), request.form.get("csrf", "").encode()
    ):
        abort(400)
    g.db = get_connection()
    g.klient = najdi_klienta(g.db, session["id"]) if "id" in session else None


@app.teardown_request
def zavri_spojenie(chyba):
    db = g.pop("db", None)
    if db is not None:
        db.close()


@app.context_processor
def popisy():
    return dict(roly=ROLY, typy=TYPY, novy_token=secrets.token_hex)


@app.template_filter("suma")
def formatuj_sumu(suma):
    return f"{suma:,.2f}".replace(",", " ").replace(".", ",")


def len_operator(f):
    @wraps(f)
    def kontrola(*args, **kwargs):
        if not g.klient or g.klient.rola != "operator":
            abort(403)
        return f(*args, **kwargs)
    return kontrola


def formular(nazov):
    return request.form.get(nazov, "").strip()


def cislo(nazov):
    hodnota = formular(nazov).replace(",", ".")
    if not re.fullmatch(r"-?[0-9]{1,10}(?:\.[0-9]{1,2})?", hodnota):
        raise ValueError("Zadajte číslo s najviac dvoma desatinnými miestami.")
    return Decimal(hodnota)


@app.get("/")
def index():
    if not g.klient:
        return render_template("prihlasenie.html")
    sql, param = UCTY_SQL, ()
    if g.klient.rola != "operator":
        sql, param = sql + " WHERE id_majitela = ?", (g.klient.id,)
    ucty = g.db.execute(sql + " ORDER BY cislo_uctu", param).fetchall()
    return render_template("ucty.html", ucty=ucty)


@app.post("/prihlasenie")
def prihlasenie():
    r = g.db.execute("SELECT id, heslo FROM klienti WHERE email = ? COLLATE NOCASE",
                     (formular("email"),)).fetchone()
    heslo = request.form.get("heslo", "")
    if r and r["heslo"].startswith(METODA_HESLA + "$"):
        platne = check_password_hash(r["heslo"], heslo)
    else:
        # Staršie účty vytvorené Javou prevedieme pri úspešnom prihlásení.
        platne = r and compare_digest(r["heslo"].encode(), heslo.encode())
        if platne:
            with g.db:
                g.db.execute("UPDATE klienti SET heslo=? WHERE id=? AND heslo=?",
                             (generate_password_hash(heslo, method=METODA_HESLA), r["id"], r["heslo"]))
    if platne:
        session.clear()
        session["id"] = r["id"]
    else:
        flash("E-mail alebo heslo je nesprávne.", "chyba")
    return redirect(url_for("index"))


@app.post("/odhlasenie")
def odhlasenie():
    session.clear()
    return redirect(url_for("index"))


def pristupny_ucet(cislo_uctu):
    if not g.klient:
        abort(403)
    u = g.db.execute(UCTY_SQL + " WHERE cislo_uctu=?", (cislo_uctu,)).fetchone()
    if not u or (g.klient.rola != "operator" and u["id_majitela"] != g.klient.id):
        abort(404)
    return u


@app.get("/ucet/<cislo_uctu>")
def detail_uctu(cislo_uctu):
    return render_template("ucet.html", u=pristupny_ucet(cislo_uctu))


def novy_pokyn():
    token = formular("pokyn")
    if not re.fullmatch("[0-9a-f]{32}", token):
        abort(400)
    vlozene = g.db.execute("INSERT INTO vykonane_pokyny VALUES (?) ON CONFLICT DO NOTHING", (token,))
    return vlozene.rowcount == 1


@app.post("/pohyb")
def pohyb():
    ucet, operacia = formular("ucet"), formular("operacia")
    if operacia not in ("vklad", "vyber"):
        abort(400)
    if operacia == "vyber" and (not g.klient or g.klient.rola != "majitel"):
        abort(403)
    try:
        suma = cislo("suma")
        if suma <= 0:
            raise ValueError("Suma musí byť väčšia ako nula.")
        with g.db:
            if novy_pokyn():
                if operacia == "vyber":
                    if pristupny_ucet(ucet)["id_majitela"] != g.klient.id:
                        abort(403)
                    zmena = g.db.execute("""
                        UPDATE ucty SET zostatok = ROUND(zostatok - ?, 2)
                        WHERE cislo_uctu = ? AND id_majitela = ?
                        AND ROUND(zostatok - ?, 2) >= -CASE WHEN typ_uctu='MINUS' THEN limit_precerpania ELSE 0 END
                    """, (str(suma), ucet, g.klient.id, str(suma)))
                    if not zmena.rowcount:
                        raise ValueError("Na účte nie je dostatok disponibilných prostriedkov.")
                else:
                    zmena = g.db.execute("UPDATE ucty SET zostatok=ROUND(zostatok + ?,2) WHERE cislo_uctu=?",
                                         (str(suma), ucet))
                    if not zmena.rowcount:
                        raise ValueError("Účet s týmto číslom neexistuje.")
        flash("Vklad bol zaúčtovaný." if operacia == "vklad" else "Výber bol zaúčtovaný.")
    except ValueError as chyba:
        flash(str(chyba), "chyba")
    if g.klient and request.form.get("detail") == "1":
        return redirect(url_for("detail_uctu", cislo_uctu=ucet))
    return redirect(url_for("index"))


@app.get("/klienti")
@app.get("/rola/<rola>")
@len_operator
def klienti(rola=None):
    poradie = {"meno": "k.meno", "priezvisko": "k.priezvisko", "email": "k.email",
               "rola": "k.pristupove_prava", "id": "k.id", "vek": "p.datum_narodenia"}
    kluc = request.args.get("zorad", "priezvisko")
    if kluc not in poradie:
        kluc = "priezvisko"
    desc = request.args.get("smer") == "desc"
    smer = "DESC" if desc != (kluc == "vek") else "ASC"
    sql = KLIENTI_SQL + (" WHERE k.pristupove_prava=?" if rola else "")
    riadky = g.db.execute(sql + f" ORDER BY {poradie[kluc]} {smer}, k.priezvisko, k.meno, k.id",
                          (rola,) if rola else ())
    return render_template("uzivatelia.html", klienti=[Klient.z_riadku(r) for r in riadky],
                           rola=rola, zorad=kluc, desc=desc)


@app.get("/uzivatel/<int:id>")
@len_operator
def detail_klienta(id):
    k = najdi_klienta(g.db, id)
    if not k:
        abort(404)
    ucty = g.db.execute(UCTY_SQL + " WHERE id_majitela=? ORDER BY cislo_uctu", (id,)).fetchall()
    return render_template("detail.html", k=k, ucty=ucty)


@app.route("/klienti/novy", methods=["GET", "POST"])
@len_operator
def novy_klient():
    if request.method == "POST":
        meno, priezvisko, email = formular("meno"), formular("priezvisko"), formular("email").lower()
        heslo, rola, datum = request.form.get("heslo", ""), formular("rola"), formular("datum")
        try:
            if not (meno and priezvisko and heslo and rola in ROLY and re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+", email)):
                raise ValueError("Skontrolujte meno, priezvisko, e-mail, heslo a rolu.")
            if datum and (not re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", datum) or date.fromisoformat(datum) > date.today()):
                raise ValueError("Skontrolujte dátum narodenia.")
            with g.db:
                zapis = g.db.execute("INSERT INTO klienti (meno,priezvisko,email,heslo,pristupove_prava) VALUES (?,?,?,?,?)",
                                     (meno, priezvisko, email, generate_password_hash(heslo, method=METODA_HESLA), rola))
                g.db.execute("INSERT INTO profily VALUES (?,?,?,?)",
                             (zapis.lastrowid, datum or None, formular("adresa"), formular("telefon")))
            flash("Klient bol pridaný.")
            return redirect(url_for("detail_klienta", id=zapis.lastrowid))
        except sqlite3.IntegrityError:
            flash("Tento e-mail už používa iný klient.", "chyba")
        except ValueError:
            flash("Skontrolujte osobné údaje a dátum narodenia.", "chyba")
    return render_template("novy_klient.html")


@app.route("/ucty/novy", methods=["GET", "POST"])
@len_operator
def novy_ucet():
    cislo_vo_formulari = None
    if request.method == "POST":
        cislo_vo_formulari = formular("ucet")
        try:
            ucet, typ, majitel = cislo_vo_formulari, formular("typ"), formular("majitel")
            if not re.fullmatch(r"[a-zA-Z0-9-]{1,34}", ucet) or typ not in TYPY:
                raise ValueError("Skontrolujte číslo a typ účtu.")
            vlastnik = najdi_klienta(g.db, majitel)
            if not vlastnik or vlastnik.rola != "majitel":
                raise ValueError("Vyberte majiteľa účtu.")
            limit = cislo("limit") if typ == "MINUS" else 0
            urok_minus = cislo("urok_minus") if typ == "MINUS" else 0
            suma, urok = cislo("zostatok"), cislo("urok")
            if min(limit, urok, urok_minus) < 0 or suma < -limit:
                raise ValueError("Skontrolujte zostatok, úrok a limit prečerpania.")
            with g.db:
                g.db.execute("INSERT INTO ucty VALUES (?,?,?,?,?,?,?)",
                             (ucet, majitel, typ, str(suma), str(urok), str(limit), str(urok_minus)))
            flash("Účet bol otvorený.")
            return redirect(url_for("detail_uctu", cislo_uctu=ucet))
        except sqlite3.IntegrityError as chyba:
            if chyba.sqlite_errorcode == sqlite3.SQLITE_CONSTRAINT_PRIMARYKEY:
                cislo_vo_formulari = None
                flash("Číslo účtu je už obsadené. Skontrolujte nový návrh a potvrďte otvorenie účtu.", "chyba")
            else:
                flash("Účet sa nepodarilo otvoriť. Skontrolujte vybraného majiteľa.", "chyba")
        except ValueError as chyba:
            flash(str(chyba), "chyba")
    osoby = g.db.execute(KLIENTI_SQL + " WHERE k.pristupove_prava='majitel' ORDER BY k.priezvisko, k.meno")
    if cislo_vo_formulari is None:
        cislo_vo_formulari = dalsie_cislo_uctu(g.db)
    return render_template("novy_ucet.html", osoby=osoby, cislo_uctu=cislo_vo_formulari)


@app.post("/urok")
@len_operator
def urok():
    ucet = formular("ucet")
    sql = """UPDATE ucty SET zostatok = ROUND(zostatok * (1 +
        CASE WHEN zostatok < 0 THEN urok_v_minuse ELSE urok END / 100.0), 2)"""
    with g.db:
        if novy_pokyn():
            if ucet:
                pristupny_ucet(ucet)
                g.db.execute(sql + " WHERE cislo_uctu=?", (ucet,))
            elif formular("rozsah") == "vsetky":
                g.db.execute(sql)
            else:
                abort(400)
    flash("Úrok bol pripísaný.")
    return redirect(url_for("detail_uctu", cislo_uctu=ucet) if ucet else url_for("index"))


@app.post("/ucet/<cislo_uctu>/zrusenie")
@len_operator
def zrusenie(cislo_uctu):
    if formular("potvrdenie") != cislo_uctu:
        flash("Na potvrdenie zadajte číslo rušeného účtu.", "chyba")
        return redirect(url_for("detail_uctu", cislo_uctu=cislo_uctu))
    with g.db:
        g.db.execute("DELETE FROM ucty WHERE cislo_uctu=?", (cislo_uctu,))
    flash("Účet bol zrušený.")
    return redirect(url_for("index"))


if __name__ == "__main__":
    app.run()
