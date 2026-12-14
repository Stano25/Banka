package sk.mojabanka.service;

import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;
import sk.mojabanka.db.Databaza;
import sk.mojabanka.db.Hesla;
import sk.mojabanka.db.KlientDao;
import sk.mojabanka.db.UcetDao;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;
import sk.mojabanka.model.TypUctu;
import sk.mojabanka.model.Ucet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Pravidlá banky a hranice transakcií. JavaFX pracuje iba s touto službou. */
public final class BankaService {
    private static final Pattern CISLO = Pattern.compile("-?[0-9]{1,10}(?:\\.[0-9]{1,2})?");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern CISLO_UCTU = Pattern.compile("[a-zA-Z0-9-]{1,34}");
    private static final Pattern DATUM = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    @FunctionalInterface
    private interface SqlPraca<T> {
        T vykonaj(Connection c) throws SQLException;
    }

    private final Databaza db;

    public BankaService(Databaza db) {
        this.db = db;
        db.zabezpecSchemu();
    }

    public Klient prihlasenyKlient(Klient k) {
        return citaj(c -> aktualny(c, k));
    }

    // ------------------------------------------------------------------ pomocné

    private <T> T citaj(SqlPraca<T> praca) {
        try (Connection c = db.spojenie()) {
            return praca.vykonaj(c);
        } catch (SQLException e) {
            throw chyba(e);
        }
    }

    /** Transakcia: pri akejkoľvek výnimke (aj BankaException) sa všetko vráti späť. */
    private <T> T transakcia(SqlPraca<T> praca) {
        try (Connection c = db.spojenie()) {
            c.setAutoCommit(false);
            try {
                T vysledok = praca.vykonaj(c);
                c.commit();
                return vysledok;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw chyba(e);
        }
    }

    private static BankaException chyba(SQLException e) {
        if (kod(e, SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE)) {
            return new BankaException("Tento e-mail už používa iný klient.");
        }
        return new BankaException("Chyba databázy: " + e.getMessage());
    }

    private static boolean kod(SQLException e, SQLiteErrorCode... kody) {
        if (e instanceof SQLiteException se) {
            for (SQLiteErrorCode k : kody) if (se.getResultCode() == k) return true;
        }
        return false;
    }

    /** Zaeviduje pokyn; vráti false, ak už bol vykonaný. */
    private static boolean novyPokyn(Connection c, String token) throws SQLException {
        if (token == null || !token.matches("[0-9a-f]{32}")) throw new BankaException("Neplatný pokyn.");
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO vykonane_pokyny VALUES (?) ON CONFLICT DO NOTHING")) {
            ps.setString(1, token);
            return ps.executeUpdate() == 1;
        }
    }

    /** Číslo s najviac dvoma desatinnými miestami (čiarka alebo bodka), ako vo webe. */
    public static BigDecimal cislo(String text) {
        String h = text == null ? "" : text.strip().replace(',', '.');
        if (!CISLO.matcher(h).matches()) {
            throw new BankaException("Zadajte číslo s najviac dvoma desatinnými miestami.");
        }
        return new BigDecimal(h);
    }

    // Obrazovka môže zostať otvorená aj po zmazaní používateľa cez web.
    private static Klient aktualny(Connection c, Klient k) throws SQLException {
        if (k == null) throw new BankaException("Najprv sa prihláste.");
        return KlientDao.najdi(c, k.id()).filter(osoba -> osoba.rola() == k.rola())
                .orElseThrow(() -> new BankaException("Prihlásenie už neplatí. Prihláste sa znova."));
    }

    private static void operator(Connection c, Klient k) throws SQLException {
        if (!aktualny(c, k).jeOperator()) throw new BankaException("Túto akciu môže vykonať iba operátor banky.");
    }

    // ------------------------------------------------------------------ prihlásenie

    /** Vráti prihláseného klienta alebo prázdne Optional pri nesprávnom e-maile/hesle. */
    public Optional<Klient> prihlas(String email, String heslo) {
        if (email == null || heslo == null || heslo.isEmpty()) return Optional.empty();
        return citaj(c -> {
            int id;
            String ulozene;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, heslo FROM klienti WHERE email = ? COLLATE NOCASE")) {
                ps.setString(1, email.strip().toLowerCase(Locale.ROOT));
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.<Klient>empty();
                    id = rs.getInt("id");
                    ulozene = rs.getString("heslo");
                }
            }
            boolean platne;
            if (Hesla.jeHash(ulozene)) {
                platne = Hesla.over(ulozene, heslo);
            } else if (ulozene.startsWith("pbkdf2:") || ulozene.startsWith("scrypt:")
                    || ulozene.startsWith("$2") || ulozene.startsWith("$argon2")) {
                return Optional.empty();
            } else {
                // Staršie účty s heslom v čistom texte prevedieme na hash pri úspešnom prihlásení.
                platne = Hesla.rovnake(ulozene, heslo);
                if (platne) {
                    try (PreparedStatement ps = c.prepareStatement("UPDATE klienti SET heslo=? WHERE id=? AND heslo=?")) {
                        ps.setString(1, Hesla.zahesluj(heslo));
                        ps.setInt(2, id);
                        ps.setString(3, ulozene);
                        ps.executeUpdate();
                    }
                }
            }
            return platne ? KlientDao.najdi(c, id) : Optional.<Klient>empty();
        });
    }

    // Účty a pohyby

    public List<Ucet> ucty(Klient k) {
        return citaj(c -> UcetDao.zoznam(c, aktualny(c, k).jeOperator() ? null : k.id()));
    }

    public List<Ucet> uctyKlienta(Klient k, int id) {
        return citaj(c -> {
            operator(c, k);
            return UcetDao.zoznam(c, id);
        });
    }

    private static Ucet pristupnyUcet(Connection c, Klient k, String cislo) throws SQLException {
        Klient osoba = aktualny(c, k);
        return UcetDao.najdi(c, cislo).filter(u -> osoba.jeOperator() || osoba.id() == u.idMajitela())
                .orElseThrow(() -> new BankaException("Účet sa nenašiel."));
    }

    public Ucet ucet(Klient k, String cislo) {
        return citaj(c -> pristupnyUcet(c, k, cislo));
    }

    private static void overSumu(BigDecimal suma) {
        if (suma == null || suma.signum() <= 0) throw new BankaException("Suma musí byť väčšia ako nula.");
        if (suma.scale() > 2 || suma.precision() - suma.scale() > 10) {
            throw new BankaException("Skontrolujte veľkosť sumy a počet desatinných miest.");
        }
    }

    private static void ulozZostatok(Connection c, Ucet u, BigDecimal suma) throws SQLException {
        // Rovnaké zaokrúhľovanie ako v peniaze.py. SQLite REAL má obmedzenú presnosť.
        BigDecimal centy = suma.setScale(2, RoundingMode.HALF_UP);
        if (centy.abs().compareTo(BigDecimal.TEN.pow(13)) >= 0) {
            throw new BankaException("Výsledný zostatok je mimo podporovaného rozsahu.");
        }
        UcetDao.zostatok(c, u.cisloUctu(), centy);
    }

    /** Verejný vklad nevracia informácie o majiteľovi ani zostatku. */
    public boolean vklad(String cislo, BigDecimal suma, String pokyn) {
        if (cislo == null || cislo.isBlank()) throw new BankaException("Zadajte číslo účtu.");
        overSumu(suma);
        return transakcia(c -> {
            if (!novyPokyn(c, pokyn)) return false;
            Ucet u = UcetDao.najdi(c, cislo.strip())
                    .orElseThrow(() -> new BankaException("Účet s týmto číslom neexistuje."));
            ulozZostatok(c, u, u.zostatok().add(suma));
            return true;
        });
    }

    public boolean vyber(Klient k, String cislo, BigDecimal suma, String pokyn) {
        if (k == null || k.jeOperator()) throw new BankaException("Výber môže vykonať iba majiteľ účtu.");
        overSumu(suma);
        return transakcia(c -> {
            if (!novyPokyn(c, pokyn)) return false;
            Ucet u = pristupnyUcet(c, k, cislo);
            BigDecimal zostatok = u.zostatok().subtract(suma);
            BigDecimal minimum = u.jeMinus() ? u.limitPrecerpania().negate() : BigDecimal.ZERO;
            if (zostatok.compareTo(minimum) < 0) {
                throw new BankaException("Na účte nie je dostatok disponibilných prostriedkov.");
            }
            ulozZostatok(c, u, zostatok);
            return true;
        });
    }

    /** Pri null sa úročia všetky účty naraz. Chyba jedného zruší celú dávku. */
    public boolean urok(Klient k, String cislo, String pokyn) {
        return transakcia(c -> {
            operator(c, k);
            if (!novyPokyn(c, pokyn)) return false;
            List<Ucet> ucty = cislo == null ? UcetDao.zoznam(c, null) : List.of(pristupnyUcet(c, k, cislo));
            for (Ucet u : ucty) {
                BigDecimal sadzba = u.zostatok().signum() < 0 ? u.urokVMinuse() : u.urok();
                ulozZostatok(c, u, u.zostatok().multiply(BigDecimal.ONE.add(sadzba.movePointLeft(2))));
            }
            return true;
        });
    }

    public void zrusUcet(Klient k, String cislo, String potvrdenie) {
        transakcia(c -> {
            operator(c, k);
            if (!cislo.equals(text(potvrdenie))) {
                throw new BankaException("Na potvrdenie zadajte číslo rušeného účtu.");
            }
            if (!UcetDao.zrus(c, cislo)) throw new BankaException("Účet sa nenašiel.");
            return null;
        });
    }

    public String dalsieCisloUctu() {
        return citaj(UcetDao::dalsieCislo);
    }

    public record NovyUcet(String cisloUctu, int idMajitela, TypUctu typ, String zostatok, String urok,
                           String limit, String urokVMinuse) { }

    public String otvorUcet(Klient k, NovyUcet n) {
        String cislo = text(n.cisloUctu());
        if (!CISLO_UCTU.matcher(cislo).matches()) throw new BankaException("Skontrolujte číslo účtu.");
        return transakcia(c -> {
            operator(c, k);
            try {
                ulozUcet(c, cislo, n, null);
            } catch (SQLException e) {
                if (kod(e, SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY)) throw new CisloObsadeneException();
                throw e;
            }
            return cislo;
        });
    }

    public void upravUcet(Klient k, String cislo, NovyUcet n) {
        transakcia(c -> {
            operator(c, k);
            // Rozhoduje aktuálny zostatok v DB, nie hodnota pri otvorení formulára.
            ulozUcet(c, cislo, n, pristupnyUcet(c, k, cislo));
            return null;
        });
    }

    private static void ulozUcet(Connection c, String cislo, NovyUcet n, Ucet povodny) throws SQLException {
        Klient vlastnik = KlientDao.najdi(c, n.idMajitela())
                .orElseThrow(() -> new BankaException("Vyberte majiteľa účtu."));
        if (vlastnik.jeOperator() && (povodny == null || povodny.idMajitela() != vlastnik.id())) {
            throw new BankaException("Vyberte majiteľa účtu.");
        }
        if (n.typ() == null) throw new BankaException("Vyberte typ účtu.");
        boolean minus = n.typ() == TypUctu.MINUS;
        BigDecimal limit = minus ? cislo(n.limit()) : BigDecimal.ZERO;
        BigDecimal urokMinus = minus ? cislo(n.urokVMinuse()) : BigDecimal.ZERO;
        BigDecimal suma = povodny == null ? cislo(n.zostatok()) : povodny.zostatok();
        BigDecimal urok = cislo(n.urok());
        if (limit.signum() < 0 || urok.signum() < 0 || urokMinus.signum() < 0) {
            throw new BankaException("Úrok a limit prečerpania musia byť nezáporné.");
        }
        // Úrok môže zvýšiť dlh nad limit. Vtedy možno upraviť sadzbu, ale nie znížiť limit.
        if (suma.compareTo(limit.negate()) < 0
                && (!minus || povodny == null || limit.compareTo(povodny.limitPrecerpania()) < 0)) {
            throw new BankaException("Zostatok je pod povoleným limitom.");
        }
        Ucet u = new Ucet(cislo, vlastnik.id(), n.typ(), suma, urok, limit, urokMinus, vlastnik.celeMeno());
        UcetDao.uloz(c, u, povodny == null);
    }

    // Klienti

    public Klient klient(Klient k, int id) {
        return citaj(c -> {
            operator(c, k);
            return vyzadujKlienta(c, id);
        });
    }

    private static Klient vyzadujKlienta(Connection c, int id) throws SQLException {
        return KlientDao.najdi(c, id).orElseThrow(() -> new BankaException("Klient sa nenašiel."));
    }

    public List<Klient> klienti(Klient k, Rola rola, String kluc, boolean zostupne) {
        return citaj(c -> {
            operator(c, k);
            return KlientDao.zoznam(c, rola, kluc, zostupne);
        });
    }

    public List<Klient> majitelia(Klient k) {
        return klienti(k, Rola.MAJITEL, "priezvisko", false);
    }

    private static String text(String s) { return s == null ? "" : s.strip(); }

    public record UdajeKlienta(String meno, String priezvisko, String email,
                              String datum, String adresa, String telefon) { }

    private static Klient overKlienta(int id, UdajeKlienta n, Rola rola) {
        String email = text(n.email()).toLowerCase(Locale.ROOT);
        if (text(n.meno()).isEmpty() || text(n.priezvisko()).isEmpty() || !EMAIL.matcher(email).matches()) {
            throw new BankaException("Skontrolujte meno, priezvisko a e-mail.");
        }
        String datum = text(n.datum());
        LocalDate narodenie = null;
        if (!datum.isEmpty()) {
            try {
                narodenie = LocalDate.parse(datum);
            } catch (DateTimeParseException e) {
                throw new BankaException("Skontrolujte dátum narodenia.");
            }
            if (!DATUM.matcher(datum).matches() || narodenie.getYear() < 1 || narodenie.isAfter(LocalDate.now())) {
                throw new BankaException("Skontrolujte dátum narodenia.");
            }
        }
        return new Klient(id, text(n.meno()), text(n.priezvisko()), email, rola, narodenie,
                text(n.adresa()), text(n.telefon()));
    }

    public int pridajKlienta(Klient k, UdajeKlienta n, Rola rola, String heslo) {
        if (k == null || !k.jeOperator()) throw new BankaException("Klienta môže pridať len operátor.");
        if (rola == null || heslo == null || heslo.isEmpty()) throw new BankaException("Vyplňte heslo a rolu.");
        Klient novy = overKlienta(0, n, rola);
        String hash = Hesla.zahesluj(heslo);  // Pomalý výpočet pred uzamknutím databázy.
        return transakcia(c -> {
            operator(c, k);
            int id = KlientDao.pridaj(c, novy, hash);
            KlientDao.ulozProfil(c, id, novy);
            return id;
        });
    }

    public void upravKlienta(Klient k, int id, UdajeKlienta n) {
        transakcia(c -> {
            operator(c, k);
            Klient zmena = overKlienta(id, n, vyzadujKlienta(c, id).rola());
            KlientDao.uprav(c, zmena);
            KlientDao.ulozProfil(c, id, zmena);
            return null;
        });
    }

    public void zmazKlienta(Klient k, int id, String potvrdenie) {
        transakcia(c -> {
            operator(c, k);
            if (id == k.id()) throw new BankaException("Nemôžete zmazať vlastné prihlásenie.");
            if (!vyzadujKlienta(c, id).email().equals(text(potvrdenie))) {
                throw new BankaException("Na potvrdenie zadajte e-mail klienta.");
            }
            KlientDao.zmaz(c, id); // ON DELETE CASCADE odstráni aj profil a účty.
            return null;
        });
    }
}
