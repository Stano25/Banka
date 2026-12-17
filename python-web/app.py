import os
import re
import secrets
import sqlite3
from datetime import date
from decimal import Decimal
from functools import wraps
from hmac import compare_digest

from flask import (
    Flask,
    abort,
    flash,
    g,
    redirect,
    render_template,
    request,
    session,
    url_for,
)

from banka import novy_pokyn, odstran_klienta, odstran_ucet, uloz_klienta, uloz_ucet
from db import dalsie_cislo_uctu, get_connection, priprav_databazu
from peniaze import Ucet, pripis_urok
from uzivatel import KLIENTI_SQL, Klient, najdi_klienta, prihlas

priprav_databazu()
app = Flask(__name__)
app.config.update(
    SECRET_KEY=os.getenv("BANKA_SECRET_KEY") or secrets.token_hex(32),
    SESSION_COOKIE_SAMESITE="Lax",
    MAX_CONTENT_LENGTH=16384,
)
ROLY = {"majitel": "Majiteľ", "operator": "Operátor"}
TYPY = {"BEZNY": "Bežný účet", "MINUS": "Účet s prečerpaním"}
UCTY_SQL = """
    SELECT u.*, k.meno, k.priezvisko FROM ucty u
    JOIN klienti k ON k.id = u.id_majitela
"""


@app.before_request
def otvor_spojenie():
    if request.view_args and request.view_args.get("id", 0) > 2**63 - 1:
        abort(404)
    if request.endpoint == "static":
        return
    if "csrf" not in session:
        session["csrf"] = secrets.token_hex(24)
    if request.method == "POST" and not compare_digest(
        session["csrf"].encode(), request.form.get("csrf", "").encode()
    ):
        abort(400)
    g.db = get_connection()
    g.klient = None
    if "id" in session:
        g.klient = najdi_klienta(g.db, session["id"])


@app.errorhandler(sqlite3.OperationalError)
def chyba_sqlite(chyba):
    if getattr(chyba, "sqlite_errorcode", None) in (
        sqlite3.SQLITE_BUSY,
        sqlite3.SQLITE_LOCKED,
    ):
        return "Databáza je dočasne obsadená. Skúste požiadavku zopakovať.", 503
    app.logger.exception("Chyba pri práci s SQLite")
    return "Databázu sa nepodarilo spracovať.", 500


@app.teardown_request
def zavri_spojenie(chyba):
    db = g.pop("db", None)
    if db is not None:
        db.close()


@app.context_processor
def popisy():
    return {"roly": ROLY, "typy": TYPY, "novy_token": secrets.token_hex}


@app.template_filter("suma")
def formatuj_sumu(suma):
    return f"{suma or 0:,.2f}".replace(",", " ").replace(".", ",")


def len_operator(f):
    @wraps(f)
    def kontrola(*args, **kwargs):
        if not g.klient or g.klient.rola != "operator":
            abort(403)
        return f(*args, **kwargs)

    return kontrola


def formular(nazov):
    return request.form.get(nazov, "").strip()


def cislo(nazov, povodna_hodnota=None):
    hodnota = formular(nazov)
    if povodna_hodnota is not None and hodnota == str(povodna_hodnota):
        return Decimal(hodnota)
    hodnota = hodnota.replace(",", ".")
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
    id_klienta = prihlas(g.db, formular("email"), request.form.get("heslo", ""))
    if id_klienta is not None:
        session.clear()
        session["id"] = id_klienta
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


def zapis_operatora():
    """Po získaní zámku znovu overíme, či druhá aplikácia nezmazala operátora."""
    g.db.execute("BEGIN IMMEDIATE")
    operator = najdi_klienta(g.db, g.klient.id)
    if not operator or operator.rola != "operator":
        abort(403)


def token_pokynu():
    token = formular("pokyn")
    if not re.fullmatch("[0-9a-f]{32}", token):
        abort(400)
    return token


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
            # INSERT tokenu získa zámok pred čítaním zostatku.
            if not novy_pokyn(g.db, token_pokynu()):
                flash("Tento pokyn už bol spracovaný.")
            elif operacia == "vyber":
                model = Ucet.z_riadku(pristupny_ucet(ucet))
                model.vyber(g.klient, suma)
                model.uloz_pohyb(g.db, "výber")
                flash("Výber bol zaúčtovaný.")
            else:
                u = g.db.execute(
                    "SELECT * FROM ucty WHERE cislo_uctu=?", (ucet,)
                ).fetchone()
                if not u:
                    raise ValueError("Účet s týmto číslom neexistuje.")
                model = Ucet.z_riadku(u)
                model.vklad(suma)
                model.uloz_pohyb(g.db, "vklad")
                flash("Vklad bol zaúčtovaný.")
    except ValueError as chyba:
        flash(str(chyba), "chyba")
    if g.klient and request.form.get("detail") == "1":
        return redirect(url_for("detail_uctu", cislo_uctu=ucet))
    return redirect(url_for("index"))


@app.get("/klienti")
@app.get("/rola/<rola>")
@len_operator
def klienti(rola=None):
    # SQL názvy stĺpcov sa nedajú viazať cez ?. Vyberáme iba z tohto zoznamu.
    poradie = {
        "meno": "k.meno",
        "priezvisko": "k.priezvisko",
        "email": "k.email",
        "rola": "k.pristupove_prava",
        "id": "k.id",
        "vek": "p.datum_narodenia",
    }
    kluc = request.args.get("zorad", "priezvisko")
    if kluc not in poradie:
        kluc = "priezvisko"
    desc = request.args.get("smer") == "desc"
    zostupne = desc
    if kluc == "vek":
        # Starší klient má skorší dátum narodenia.
        zostupne = not desc

    smer = "ASC"
    if zostupne:
        smer = "DESC"

    sql = KLIENTI_SQL
    parametre = ()
    if rola:
        sql += " WHERE k.pristupove_prava=?"
        parametre = (rola,)
    sql += f" ORDER BY {poradie[kluc]} {smer}, k.priezvisko, k.meno, k.id"

    hladat = request.args.get("hladat", "").strip()
    hladany_text = hladat.casefold()
    zoznam = []
    for riadok in g.db.execute(sql, parametre):
        klient = Klient.z_riadku(riadok)
        if hladat:
            telefon = klient.telefon or ""
            text = f"{klient.meno} {klient.priezvisko} {klient.email} {telefon}"
            if hladany_text not in text.casefold():
                continue
        zoznam.append(klient)
    return render_template(
        "uzivatelia.html",
        klienti=zoznam,
        hladat=hladat,
        rola=rola,
        zorad=kluc,
        desc=desc,
    )


@app.get("/uzivatel/<int:id>")
@len_operator
def detail_klienta(id):
    k = najdi_klienta(g.db, id)
    if not k:
        abort(404)
    ucty = g.db.execute(
        UCTY_SQL + " WHERE id_majitela=? ORDER BY cislo_uctu", (id,)
    ).fetchall()
    return render_template("detail.html", k=k, ucty=ucty)


def udaje_klienta():
    meno, priezvisko, email = (
        formular("meno"),
        formular("priezvisko"),
        formular("email").lower(),
    )
    if not (meno and priezvisko and re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+", email)):
        raise ValueError("Skontrolujte meno, priezvisko a e-mail.")
    datum = formular("datum")
    narodenie = None
    if datum:
        try:
            narodenie = date.fromisoformat(datum)
        except ValueError:
            raise ValueError("Skontrolujte dátum narodenia.") from None
        if datum != narodenie.isoformat() or narodenie > date.today():
            raise ValueError("Skontrolujte dátum narodenia.")
    return (meno, priezvisko, email), (
        narodenie,
        formular("adresa"),
        formular("telefon"),
    )


@app.route("/klienti/novy", methods=["GET", "POST"])
@app.route(
    "/uzivatel/<int:id>/uprava", methods=["GET", "POST"], endpoint="uprav_klienta"
)
@len_operator
def novy_klient(id=None):
    klient = None
    if id is not None:
        klient = najdi_klienta(g.db, id)
        if klient is None:
            abort(404)
    if request.method == "POST":
        try:
            (meno, priezvisko, email), (datum, adresa, telefon) = udaje_klienta()
            if klient is None:
                heslo, rola = request.form.get("heslo", ""), formular("rola")
                if not heslo or rola not in ROLY:
                    raise ValueError("Vyplňte heslo a vyberte rolu.")
            else:
                rola = klient.rola
            osoba = Klient(id, meno, priezvisko, email, rola, datum, adresa, telefon)
            if klient is None:
                osoba.nastav_heslo(heslo)
            with g.db:
                zapis_operatora()
                id = uloz_klienta(g.db, osoba)
                if id is None:
                    abort(404)
            if klient is None:
                flash("Klient bol pridaný.")
            else:
                flash("Údaje klienta boli uložené.")
            return redirect(url_for("detail_klienta", id=id))
        except sqlite3.IntegrityError:
            flash("Tento e-mail už používa iný klient.", "chyba")
        except ValueError as chyba:
            flash(str(chyba), "chyba")
    return render_template("novy_klient.html", klient=klient)


@app.post("/uzivatel/<int:id>/zmazanie")
@len_operator
def zmaz_klienta(id):
    if id == g.klient.id:
        abort(403)
    with g.db:
        zapis_operatora()
        klient = najdi_klienta(g.db, id)
        if not klient:
            abort(404)
        if formular("potvrdenie") != klient.email:
            flash("Na potvrdenie zadajte e-mail klienta.", "chyba")
            return redirect(url_for("detail_klienta", id=id))
        odstran_klienta(g.db, id)
    flash("Klient a jeho účty boli zmazané.")
    return redirect(url_for("klienti"))


def nastavenia_uctu(povodny_ucet=None):
    typ, majitel = formular("typ"), formular("majitel")
    if typ not in TYPY:
        raise ValueError("Vyberte typ účtu.")
    vlastnik = najdi_klienta(g.db, majitel)
    povodny_majitel = None
    povodny_urok = None
    povodny_limit = None
    povodny_urok_minus = None
    if povodny_ucet:
        povodny_majitel = povodny_ucet["id_majitela"]
        povodny_urok = povodny_ucet["urok"]
        povodny_limit = povodny_ucet["limit_precerpania"]
        povodny_urok_minus = povodny_ucet["urok_v_minuse"]

    if not vlastnik or (vlastnik.rola != "majitel" and vlastnik.id != povodny_majitel):
        raise ValueError("Vyberte majiteľa účtu.")
    urok = cislo("urok", povodny_urok)
    limit = Decimal(0)
    urok_minus = Decimal(0)
    if typ == "MINUS":
        limit = cislo("limit", povodny_limit)
        urok_minus = cislo("urok_minus", povodny_urok_minus)
    if min(limit, urok, urok_minus) < 0:
        raise ValueError("Úrok a limit prečerpania musia byť nezáporné.")
    return vlastnik.id, typ, urok, limit, urok_minus


@app.route("/ucty/novy", methods=["GET", "POST"])
@len_operator
def novy_ucet():
    cislo_vo_formulari = None
    if request.method == "POST":
        cislo_vo_formulari = formular("ucet")
        try:
            ucet = cislo_vo_formulari
            if not re.fullmatch(r"[a-zA-Z0-9-]{1,34}", ucet):
                raise ValueError("Skontrolujte číslo účtu.")
            suma = cislo("zostatok")
            with g.db:
                zapis_operatora()
                majitel, typ, urok, limit, urok_minus = nastavenia_uctu()
                if suma < -limit:
                    raise ValueError("Počiatočný zostatok je pod povoleným limitom.")
                uloz_ucet(g.db, ucet, majitel, typ, urok, limit, urok_minus, suma)
            flash("Účet bol otvorený.")
            return redirect(url_for("detail_uctu", cislo_uctu=ucet))
        except sqlite3.IntegrityError as chyba:
            if chyba.sqlite_errorcode == sqlite3.SQLITE_CONSTRAINT_PRIMARYKEY:
                cislo_vo_formulari = None
                flash(
                    "Číslo účtu je už obsadené. Skontrolujte nový návrh a potvrďte otvorenie účtu.",
                    "chyba",
                )
            else:
                flash(
                    "Účet sa nepodarilo otvoriť. Skontrolujte vybraného majiteľa.",
                    "chyba",
                )
        except ValueError as chyba:
            flash(str(chyba), "chyba")
    osoby = g.db.execute(
        KLIENTI_SQL
        + " WHERE k.pristupove_prava='majitel' ORDER BY k.priezvisko, k.meno"
    )
    if cislo_vo_formulari is None:
        cislo_vo_formulari = dalsie_cislo_uctu(g.db)
    return render_template(
        "novy_ucet.html", osoby=osoby, cislo_uctu=cislo_vo_formulari, ucet=None
    )


@app.route("/ucet/<cislo_uctu>/uprava", methods=["GET", "POST"])
@len_operator
def uprav_ucet(cislo_uctu):
    if request.method == "POST":
        try:
            with g.db:
                zapis_operatora()
                ucet = pristupny_ucet(cislo_uctu)
                majitel, typ, urok, limit, urok_minus = nastavenia_uctu(ucet)
                zostatok = Decimal(str(ucet["zostatok"]))
                if typ == "BEZNY" and zostatok < 0:
                    raise ValueError(
                        "Účet so záporným zostatkom sa nedá zmeniť na bežný účet."
                    )
                povodny_limit = Decimal(str(ucet["limit_precerpania"] or 0))
                if limit < povodny_limit and zostatok < -limit:
                    raise ValueError("Zostatok je pod novým limitom prečerpania.")
                uloz_ucet(g.db, cislo_uctu, majitel, typ, urok, limit, urok_minus)
            flash("Zmeny účtu boli uložené.")
            return redirect(url_for("detail_uctu", cislo_uctu=cislo_uctu))
        except ValueError as chyba:
            flash(str(chyba), "chyba")
    ucet = pristupny_ucet(cislo_uctu)
    osoby = g.db.execute(
        KLIENTI_SQL
        + """
        WHERE k.pristupove_prava='majitel' OR k.id=? ORDER BY k.priezvisko, k.meno
    """,
        (ucet["id_majitela"],),
    )
    return render_template(
        "novy_ucet.html", osoby=osoby, cislo_uctu=cislo_uctu, ucet=ucet
    )


@app.post("/urok")
@len_operator
def urok():
    ucet = formular("ucet")
    if not ucet and formular("rozsah") != "vsetky":
        abort(400)
    try:
        with g.db:
            zapis_operatora()
            if ucet:
                pristupny_ucet(ucet)
            if novy_pokyn(g.db, token_pokynu()):
                pripis_urok(g.db, ucet)
                flash("Úrok bol pripísaný.")
            else:
                flash("Tento pokyn už bol spracovaný.")
    except ValueError as chyba:
        flash(str(chyba), "chyba")
    if ucet:
        return redirect(url_for("detail_uctu", cislo_uctu=ucet))
    return redirect(url_for("index"))


@app.post("/ucet/<cislo_uctu>/zrusenie")
@len_operator
def zrusenie(cislo_uctu):
    if formular("potvrdenie") != cislo_uctu:
        flash("Na potvrdenie zadajte číslo rušeného účtu.", "chyba")
        return redirect(url_for("detail_uctu", cislo_uctu=cislo_uctu))
    with g.db:
        zapis_operatora()
        if not odstran_ucet(g.db, cislo_uctu):
            abort(404)
    flash("Účet bol zrušený.")
    return redirect(url_for("index"))


if __name__ == "__main__":
    app.run()
