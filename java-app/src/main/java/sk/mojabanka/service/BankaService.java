package sk.mojabanka.service;

import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;
import sk.mojabanka.db.Databaza;
import sk.mojabanka.db.Hesla;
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
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Celá biznis logika banky. Pravidlá a SQL zodpovedajú Python webu (app.py), aby obe aplikácie
 * nad spoločnou databázou správali rovnako: zostatky sa menia priamo v SQL (ROUND na 2 miesta),
 * každý pokyn sa vykoná najviac raz (tabuľka vykonane_pokyny).
 */
public final class BankaService {
    private static final String UCTY_SQL = """
            SELECT u.*, k.meno, k.priezvisko FROM ucty u
            JOIN klienti k ON k.id = u.id_majitela
            """;
    private static final String KLIENTI_SQL = """
            SELECT k.id, k.meno, k.priezvisko, k.email, k.pristupove_prava,
                   p.datum_narodenia, p.adresa, p.telefon
            FROM klienti k LEFT JOIN profily p ON p.id_klienta = k.id
            """;
    private static final Pattern CISLO = Pattern.compile("-?[0-9]{1,10}(?:\\.[0-9]{1,2})?");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final Pattern CISLO_UCTU = Pattern.compile("[a-zA-Z0-9-]{1,34}");
    private static final Pattern DATUM = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    /** Povolené kľúče zoradenia klientov -> SQL stĺpec (rovnako ako vo webe). */
    private static final Map<String, String> PORADIE = Map.of(
            "meno", "k.meno", "priezvisko", "k.priezvisko", "email", "k.email",
            "rola", "k.pristupove_prava", "id", "k.id", "vek", "p.datum_narodenia");

    @FunctionalInterface
    private interface SqlPraca<T> {
        T vykonaj(Connection c) throws SQLException;
    }

    private final Databaza db;

    public BankaService(Databaza db) {
        this.db = db;
        db.zabezpecSchemu();
    }

    public Databaza databaza() { return db; }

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

    private static BigDecimal peniaze(double d) {
        return BigDecimal.valueOf(d).setScale(2, RoundingMode.HALF_UP);
    }

    private static Ucet mapUcet(ResultSet rs) throws SQLException {
        return new Ucet(rs.getString("cislo_uctu"), rs.getInt("id_majitela"),
                TypUctu.valueOf(rs.getString("typ_uctu")),
                peniaze(rs.getDouble("zostatok")), peniaze(rs.getDouble("urok")),
                peniaze(rs.getDouble("limit_precerpania")), peniaze(rs.getDouble("urok_v_minuse")),
                rs.getString("meno") + " " + rs.getString("priezvisko"));
    }

    private static Klient mapKlient(ResultSet rs) throws SQLException {
        String datum = rs.getString("datum_narodenia");
        return new Klient(rs.getInt("id"), rs.getString("meno"), rs.getString("priezvisko"),
                rs.getString("email"), Rola.zKodu(rs.getString("pristupove_prava")),
                datum == null || datum.isBlank() ? null : LocalDate.parse(datum),
                rs.getString("adresa"), rs.getString("telefon"));
    }

    private static void vyzadujOperatora(Klient k) {
        if (k == null || !k.jeOperator()) throw new BankaException("Túto akciu môže vykonať iba operátor banky.");
    }

    // ------------------------------------------------------------------ prihlásenie

    /** Vráti prihláseného klienta alebo prázdne Optional pri nesprávnom e-maile/hesle. */
    public Optional<Klient> prihlas(String email, String heslo) {
        if (email == null || heslo == null) return Optional.empty();
        return citaj(c -> {
            int id;
            String ulozene;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, heslo FROM klienti WHERE email = ? COLLATE NOCASE")) {
                ps.setString(1, email.strip());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.<Klient>empty();
                    id = rs.getInt("id");
                    ulozene = rs.getString("heslo");
                }
            }
            boolean platne;
            if (Hesla.jeHash(ulozene)) {
                platne = Hesla.over(ulozene, heslo);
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
            return platne ? najdiKlienta(c, id) : Optional.<Klient>empty();
        });
    }

    private static Optional<Klient> najdiKlienta(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(KLIENTI_SQL + " WHERE k.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapKlient(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Klient> klient(int id) {
        return citaj(c -> najdiKlienta(c, id));
    }

    // ------------------------------------------------------------------ účty

    /** Operátor vidí všetky účty, majiteľ iba svoje. */
    public List<Ucet> ucty(Klient k) {
        return citaj(c -> {
            boolean vsetky = k.jeOperator();
            try (PreparedStatement ps = c.prepareStatement(
                    UCTY_SQL + (vsetky ? "" : " WHERE id_majitela = ?") + " ORDER BY cislo_uctu")) {
                if (!vsetky) ps.setInt(1, k.id());
                return zoznamUctov(ps);
            }
        });
    }

    public List<Ucet> uctyKlienta(Klient prihlaseny, int idKlienta) {
        vyzadujOperatora(prihlaseny);
        return citaj(c -> {
            try (PreparedStatement ps = c.prepareStatement(UCTY_SQL + " WHERE id_majitela=? ORDER BY cislo_uctu")) {
                ps.setInt(1, idKlienta);
                return zoznamUctov(ps);
            }
        });
    }

    private static List<Ucet> zoznamUctov(PreparedStatement ps) throws SQLException {
        List<Ucet> zoznam = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) zoznam.add(mapUcet(rs));
        }
        return zoznam;
    }

    private static Ucet pristupnyUcet(Connection c, Klient k, String cisloUctu) throws SQLException {
        if (k == null) throw new BankaException("Najprv sa prihláste.");
        try (PreparedStatement ps = c.prepareStatement(UCTY_SQL + " WHERE cislo_uctu=?")) {
            ps.setString(1, cisloUctu);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Ucet u = mapUcet(rs);
                    if (k.jeOperator() || u.idMajitela() == k.id()) return u;
                }
            }
        }
        throw new BankaException("Účet sa nenašiel.");
    }

    public Ucet ucet(Klient k, String cisloUctu) {
        return citaj(c -> pristupnyUcet(c, k, cisloUctu));
    }

    /**
     * Vklad môže urobiť ktokoľvek, aj neprihlásený.
     * @return false, ak bol tento pokyn už spracovaný (nič sa nezmenilo)
     */
    public boolean vklad(String cisloUctu, BigDecimal suma, String pokyn) {
        if (cisloUctu == null || cisloUctu.isBlank()) throw new BankaException("Zadajte číslo účtu.");
        if (suma.signum() <= 0) throw new BankaException("Suma musí byť väčšia ako nula.");
        return transakcia(c -> {
            if (!novyPokyn(c, pokyn)) return false;
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE ucty SET zostatok=ROUND(zostatok + ?,2) WHERE cislo_uctu=?")) {
                ps.setString(1, suma.toPlainString());
                ps.setString(2, cisloUctu.strip());
                if (ps.executeUpdate() == 0) throw new BankaException("Účet s týmto číslom neexistuje.");
            }
            return true;
        });
    }

    /** Výber môže urobiť iba majiteľ účtu; nesmie prekročiť zostatok (resp. limit prečerpania). */
    public boolean vyber(Klient k, String cisloUctu, BigDecimal suma, String pokyn) {
        if (k == null || k.rola() != Rola.MAJITEL) throw new BankaException("Výber môže vykonať iba majiteľ účtu.");
        if (suma.signum() <= 0) throw new BankaException("Suma musí byť väčšia ako nula.");
        return transakcia(c -> {
            if (!novyPokyn(c, pokyn)) return false;
            if (pristupnyUcet(c, k, cisloUctu).idMajitela() != k.id()) {
                throw new BankaException("Výber môže vykonať iba majiteľ účtu.");
            }
            try (PreparedStatement ps = c.prepareStatement("""
                    UPDATE ucty SET zostatok = ROUND(zostatok - ?, 2)
                    WHERE cislo_uctu = ? AND id_majitela = ?
                    AND ROUND(zostatok - ?, 2) >= -CASE WHEN typ_uctu='MINUS' THEN limit_precerpania ELSE 0 END
                    """)) {
                ps.setString(1, suma.toPlainString());
                ps.setString(2, cisloUctu);
                ps.setInt(3, k.id());
                ps.setString(4, suma.toPlainString());
                if (ps.executeUpdate() == 0) {
                    throw new BankaException("Na účte nie je dostatok disponibilných prostriedkov.");
                }
            }
            return true;
        });
    }

    /** Pripíše úrok jednému účtu (cisloUctu) alebo všetkým (cisloUctu == null). Iba operátor. */
    public boolean urok(Klient k, String cisloUctu, String pokyn) {
        vyzadujOperatora(k);
        final String sql = """
                UPDATE ucty SET zostatok = ROUND(zostatok * (1 +
                CASE WHEN zostatok < 0 THEN urok_v_minuse ELSE urok END / 100.0), 2)""";
        return transakcia(c -> {
            if (!novyPokyn(c, pokyn)) return false;
            if (cisloUctu != null) {
                pristupnyUcet(c, k, cisloUctu);
                try (PreparedStatement ps = c.prepareStatement(sql + " WHERE cislo_uctu=?")) {
                    ps.setString(1, cisloUctu);
                    ps.executeUpdate();
                }
            } else {
                try (Statement s = c.createStatement()) {
                    s.executeUpdate(sql);
                }
            }
            return true;
        });
    }

    /** Zrušenie účtu; na potvrdenie treba zopakovať jeho číslo. Iba operátor. */
    public void zrusUcet(Klient k, String cisloUctu, String potvrdenie) {
        vyzadujOperatora(k);
        if (!cisloUctu.equals(potvrdenie == null ? "" : potvrdenie.strip())) {
            throw new BankaException("Na potvrdenie zadajte číslo rušeného účtu.");
        }
        transakcia(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM ucty WHERE cislo_uctu=?")) {
                ps.setString(1, cisloUctu);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public record NovyUcet(String cisloUctu, int idMajitela, TypUctu typ, String zostatok, String urok,
                           String limit, String urokVMinuse) { }

    /** Otvorí účet. Pri obsadenom čísle vyhodí {@link CisloObsadeneException}. */
    public String otvorUcet(Klient k, NovyUcet n) {
        vyzadujOperatora(k);
        String ucet = n.cisloUctu() == null ? "" : n.cisloUctu().strip();
        if (!CISLO_UCTU.matcher(ucet).matches() || n.typ() == null) {
            throw new BankaException("Skontrolujte číslo a typ účtu.");
        }
        Klient vlastnik = klient(n.idMajitela()).orElse(null);
        if (vlastnik == null || vlastnik.rola() != Rola.MAJITEL) throw new BankaException("Vyberte majiteľa účtu.");
        boolean minus = n.typ() == TypUctu.MINUS;
        BigDecimal limit = minus ? cislo(n.limit()) : BigDecimal.ZERO;
        BigDecimal urokMinus = minus ? cislo(n.urokVMinuse()) : BigDecimal.ZERO;
        BigDecimal suma = cislo(n.zostatok());
        BigDecimal urok = cislo(n.urok());
        if (limit.signum() < 0 || urok.signum() < 0 || urokMinus.signum() < 0 || suma.compareTo(limit.negate()) < 0) {
            throw new BankaException("Skontrolujte zostatok, úrok a limit prečerpania.");
        }
        try (Connection c = db.spojenie()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO ucty VALUES (?,?,?,?,?,?,?)")) {
                ps.setString(1, ucet);
                ps.setInt(2, n.idMajitela());
                ps.setString(3, n.typ().name());
                ps.setString(4, suma.toPlainString());
                ps.setString(5, urok.toPlainString());
                ps.setString(6, limit.toPlainString());
                ps.setString(7, urokMinus.toPlainString());
                ps.executeUpdate();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (kod(e, SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY)) throw new CisloObsadeneException();
            if (kod(e, SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY)) {
                throw new BankaException("Účet sa nepodarilo otvoriť. Skontrolujte vybraného majiteľa.");
            }
            throw chyba(e);
        }
        return ucet;
    }

    /** Navrhne ďalšie voľné číslo účtu vo formáte SK + 14 číslic (port z python-web/db.py). */
    public String dalsieCisloUctu() {
        return citaj(c -> {
            String vzor = "SK" + "[0-9]".repeat(14);
            String posledne;
            try (PreparedStatement ps = c.prepareStatement("SELECT MAX(cislo_uctu) FROM ucty WHERE cislo_uctu GLOB ?")) {
                ps.setString(1, vzor);
                try (ResultSet rs = ps.executeQuery()) {
                    posledne = rs.next() ? rs.getString(1) : null;
                }
            }
            if (posledne == null) return "SK10000000000001";
            if (!posledne.equals("SK99999999999999")) {
                return String.format("SK%014d", Long.parseLong(posledne.substring(2)) + 1);
            }
            long kandidat = 1;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT cislo_uctu FROM ucty WHERE cislo_uctu GLOB ? ORDER BY cislo_uctu")) {
                ps.setString(1, vzor);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long hodnota = Long.parseLong(rs.getString(1).substring(2));
                        if (hodnota > kandidat) break;
                        if (hodnota == kandidat) kandidat++;
                    }
                }
            }
            return kandidat < 100_000_000_000_000L ? String.format("SK%014d", kandidat) : "";
        });
    }

    // ------------------------------------------------------------------ klienti

    /**
     * Zoznam klientov (iba operátor).
     * @param rola filter roly alebo null pre všetkých
     * @param kluc meno | priezvisko | email | rola | id | vek
     */
    public List<Klient> klienti(Klient k, Rola rola, String kluc, boolean zostupne) {
        vyzadujOperatora(k);
        if (!PORADIE.containsKey(kluc)) kluc = "priezvisko";
        // Vek sa radí podľa dátumu narodenia, preto je smer opačný (rovnako ako vo webe).
        String smer = zostupne != kluc.equals("vek") ? "DESC" : "ASC";
        String sql = KLIENTI_SQL + (rola != null ? " WHERE k.pristupove_prava=?" : "")
                + " ORDER BY " + PORADIE.get(kluc) + " " + smer + ", k.priezvisko, k.meno, k.id";
        return citaj(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                if (rola != null) ps.setString(1, rola.kod());
                List<Klient> zoznam = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) zoznam.add(mapKlient(rs));
                }
                return zoznam;
            }
        });
    }

    public List<Klient> majitelia(Klient k) {
        return klienti(k, Rola.MAJITEL, "priezvisko", false);
    }

    public record NovyKlient(String meno, String priezvisko, String email, String heslo, Rola rola,
                             String datum, String adresa, String telefon) { }

    /** Pridá klienta s profilom. Vráti jeho ID. Iba operátor. */
    public int pridajKlienta(Klient k, NovyKlient n) {
        vyzadujOperatora(k);
        String meno = n.meno().strip(), priezvisko = n.priezvisko().strip();
        String email = n.email().strip().toLowerCase();
        String datum = n.datum() == null ? "" : n.datum().strip();
        if (meno.isEmpty() || priezvisko.isEmpty() || n.heslo().isEmpty() || n.rola() == null
                || !EMAIL.matcher(email).matches()) {
            throw new BankaException("Skontrolujte meno, priezvisko, e-mail, heslo a rolu.");
        }
        try {
            if (!datum.isEmpty()) {
                if (!DATUM.matcher(datum).matches() || LocalDate.parse(datum).isAfter(LocalDate.now())) {
                    throw new BankaException("Skontrolujte dátum narodenia.");
                }
            }
        } catch (DateTimeParseException e) {
            throw new BankaException("Skontrolujte dátum narodenia.");
        }
        String hash = Hesla.zahesluj(n.heslo());   // pomalé (1 000 000 iterácií) - mimo transakcie
        try (Connection c = db.spojenie()) {
            c.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO klienti (meno,priezvisko,email,heslo,pristupove_prava) VALUES (?,?,?,?,?)")) {
                    ps.setString(1, meno);
                    ps.setString(2, priezvisko);
                    ps.setString(3, email);
                    ps.setString(4, hash);
                    ps.setString(5, n.rola().kod());
                    ps.executeUpdate();
                    try (Statement s = c.createStatement(); ResultSet kluce = s.executeQuery("SELECT last_insert_rowid()")) {
                        kluce.next();
                        id = kluce.getInt(1);
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO profily VALUES (?,?,?,?)")) {
                    ps.setInt(1, id);
                    ps.setString(2, datum.isEmpty() ? null : datum);
                    ps.setString(3, n.adresa() == null ? "" : n.adresa().strip());
                    ps.setString(4, n.telefon() == null ? "" : n.telefon().strip());
                    ps.executeUpdate();
                }
                c.commit();
                return id;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (kod(e, SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE)) {
                throw new BankaException("Tento e-mail už používa iný klient.");
            }
            throw chyba(e);
        }
    }
}
