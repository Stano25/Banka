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
from werkzeug.security import check_password_hash, generate_password_hash

from db import dalsie_cislo_uctu, get_connection, priprav_databazu
from peniaze import pripis_urok, uloz_zostatok
from uzivatel import KLIENTI_SQL, Klient, najdi_klienta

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
METODA_HESLA = "pbkdf2:sha256:1000000"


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
    g.klient = najdi_klienta(g.db, session["id"]) if "id" in session else None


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
    r = g.db.execute(
        "SELECT id, heslo FROM klienti WHERE email = ? COLLATE NOCASE",
        (formular("email").lower(),),
    ).fetchone()
    heslo = request.form.get("heslo", "")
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
            with g.db:
                g.db.execute(
                    "UPDATE klienti SET heslo=? WHERE id=? AND heslo=?",
                    (
                        generate_password_hash(heslo, method=METODA_HESLA),
                        r["id"],
                        r["heslo"],
                    ),
                )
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


def zapis_operatora():
    """Po získaní zámku znovu overíme, či druhá aplikácia nezmazala operátora."""
    g.db.execute("BEGIN IMMEDIATE")
    operator = najdi_klienta(g.db, g.klient.id)
    if not operator or operator.rola != "operator":
        abort(403)


def novy_pokyn():
    """Token aj zmena zostatku sa uložia spolu, pri chybe sa obe vrátia."""
    token = formular("pokyn")
    if not re.fullmatch("[0-9a-f]{32}", token):
        abort(400)
    vlozene = g.db.execute(
        "INSERT INTO vykonane_pokyny VALUES (?) ON CONFLICT DO NOTHING", (token,)
    )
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
            # INSERT tokenu získa zámok pred čítaním zostatku.
            if not novy_pokyn():
                flash("Tento pokyn už bol spracovaný.")
            elif operacia == "vyber":
                u = pristupny_ucet(ucet)
                zostatok = Decimal(str(u["zostatok"])) - suma
                limit = u["limit_precerpania"] if u["typ_uctu"] == "MINUS" else 0
                if zostatok < -Decimal(str(limit or 0)):
                    raise ValueError(
                        "Na účte nie je dostatok disponibilných prostriedkov."
                    )
                uloz_zostatok(g.db, ucet, zostatok)
                flash("Výber bol zaúčtovaný.")
            else:
                u = g.db.execute(
                    "SELECT zostatok FROM ucty WHERE cislo_uctu=?", (ucet,)
                ).fetchone()
                if not u:
                    raise ValueError("Účet s týmto číslom neexistuje.")
                uloz_zostatok(g.db, ucet, Decimal(str(u["zostatok"])) + suma)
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
    smer = "DESC" if desc != (kluc == "vek") else "ASC"
    sql = KLIENTI_SQL + (" WHERE k.pristupove_prava=?" if rola else "")
    riadky = g.db.execute(
        sql + f" ORDER BY {poradie[kluc]} {smer}, k.priezvisko, k.meno, k.id",
        (rola,) if rola else (),
    )
    hladat = request.args.get("hladat", "").strip()
    zoznam = [Klient.z_riadku(r) for r in riadky]
    if hladat:
        # SQLite NOCASE má obmedzenú podporu diakritiky.
        zoznam = [
            k
            for k in zoznam
            if hladat.casefold()
            in f"{k.meno} {k.priezvisko} {k.email} {k.telefon or ''}".casefold()
        ]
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
    if datum:
        try:
            narodenie = date.fromisoformat(datum)
        except ValueError:
            raise ValueError("Skontrolujte dátum narodenia.") from None
        if datum != narodenie.isoformat() or narodenie > date.today():
            raise ValueError("Skontrolujte dátum narodenia.")
    return (meno, priezvisko, email), (
        datum or None,
        formular("adresa"),
        formular("telefon"),
    )


@app.route("/klienti/novy", methods=["GET", "POST"])
@app.route(
    "/uzivatel/<int:id>/uprava", methods=["GET", "POST"], endpoint="uprav_klienta"
)
@len_operator
def novy_klient(id=None):
    klient = najdi_klienta(g.db, id) if id is not None else None
    if id is not None and klient is None:
        abort(404)
    if request.method == "POST":
        try:
            osoba, profil = udaje_klienta()
            if klient is None:
                heslo, rola = request.form.get("heslo", ""), formular("rola")
                if not heslo or rola not in ROLY:
                    raise ValueError("Vyplňte heslo a vyberte rolu.")
                heslo = generate_password_hash(heslo, method=METODA_HESLA)
            with g.db:
                zapis_operatora()
                if klient is None:
                    zapis = g.db.execute(
                        """
                        INSERT INTO klienti (meno, priezvisko, email, heslo, pristupove_prava)
                        VALUES (?, ?, ?, ?, ?)
                    """,
                        (*osoba, heslo, rola),
                    )
                    id = zapis.lastrowid
                else:
                    zapis = g.db.execute(
                        "UPDATE klienti SET meno=?, priezvisko=?, email=? WHERE id=?",
                        (*osoba, id),
                    )
                    if not zapis.rowcount:
                        abort(404)
                g.db.execute(
                    """
                    INSERT INTO profily (id_klienta, datum_narodenia, adresa, telefon)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT(id_klienta) DO UPDATE SET datum_narodenia=excluded.datum_narodenia,
                        adresa=excluded.adresa, telefon=excluded.telefon
                """,
                    (id, *profil),
                )
            flash("Údaje klienta boli uložené." if klient else "Klient bol pridaný.")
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
        g.db.execute("DELETE FROM klienti WHERE id=?", (id,))
    flash("Klient a jeho účty boli zmazané.")
    return redirect(url_for("klienti"))


def nastavenia_uctu(povodny_ucet=None):
    typ, majitel = formular("typ"), formular("majitel")
    if typ not in TYPY:
        raise ValueError("Vyberte typ účtu.")
    vlastnik = najdi_klienta(g.db, majitel)
    povodny_majitel = povodny_ucet["id_majitela"] if povodny_ucet else None
    if not vlastnik or (vlastnik.rola != "majitel" and vlastnik.id != povodny_majitel):
        raise ValueError("Vyberte majiteľa účtu.")
    urok = cislo("urok", povodny_ucet["urok"] if povodny_ucet else None)
    limit = urok_minus = Decimal(0)
    if typ == "MINUS":
        limit = cislo(
            "limit", povodny_ucet["limit_precerpania"] if povodny_ucet else None
        )
        urok_minus = cislo(
            "urok_minus", povodny_ucet["urok_v_minuse"] if povodny_ucet else None
        )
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
                g.db.execute(
                    """INSERT INTO ucty
                       (cislo_uctu, id_majitela, typ_uctu, zostatok, urok, limit_precerpania, urok_v_minuse)
                       VALUES (?,?,?,?,?,?,?)""",
                    (
                        ucet,
                        majitel,
                        typ,
                        str(suma),
                        str(urok),
                        str(limit),
                        str(urok_minus),
                    ),
                )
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
                g.db.execute(
                    """
                    UPDATE ucty SET id_majitela=?, typ_uctu=?, urok=?, limit_precerpania=?, urok_v_minuse=?
                    WHERE cislo_uctu=?
                """,
                    (majitel, typ, str(urok), str(limit), str(urok_minus), cislo_uctu),
                )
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
            if novy_pokyn():
                pripis_urok(g.db, ucet)
                flash("Úrok bol pripísaný.")
            else:
                flash("Tento pokyn už bol spracovaný.")
    except ValueError as chyba:
        flash(str(chyba), "chyba")
    return redirect(
        url_for("detail_uctu", cislo_uctu=ucet) if ucet else url_for("index")
    )


@app.post("/ucet/<cislo_uctu>/zrusenie")
@len_operator
def zrusenie(cislo_uctu):
    if formular("potvrdenie") != cislo_uctu:
        flash("Na potvrdenie zadajte číslo rušeného účtu.", "chyba")
        return redirect(url_for("detail_uctu", cislo_uctu=cislo_uctu))
    with g.db:
        zapis_operatora()
        zapis = g.db.execute("DELETE FROM ucty WHERE cislo_uctu=?", (cislo_uctu,))
        if not zapis.rowcount:
            abort(404)
    flash("Účet bol zrušený.")
    return redirect(url_for("index"))


if __name__ == "__main__":
    app.run()
