package sk.mojabanka.db;

import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Prístup ku klientom. Heslo sa nečíta do objektov posielaných do JavaFX. */
public final class KlientDao {
    private KlientDao() { }

    private static final String SELECT = """
            SELECT k.id, k.meno, k.priezvisko, k.email, k.pristupove_prava,
                   p.datum_narodenia, p.adresa, p.telefon
            FROM klienti k LEFT JOIN profily p ON p.id_klienta = k.id
            """;
    private static final Map<String, String> PORADIE = Map.of(
            "meno", "k.meno", "priezvisko", "k.priezvisko", "email", "k.email",
            "rola", "k.pristupove_prava", "id", "k.id", "vek", "p.datum_narodenia");

    private static Klient zRiadku(ResultSet rs) throws SQLException {
        String datum = rs.getString("datum_narodenia");
        LocalDate narodenie = null;
        if (datum != null && !datum.isBlank()) {
            narodenie = LocalDate.parse(datum);
        }
        return new Klient(rs.getInt("id"), rs.getString("meno"), rs.getString("priezvisko"),
                rs.getString("email"), Rola.zKodu(rs.getString("pristupove_prava")),
                narodenie,
                rs.getString("adresa"), rs.getString("telefon"));
    }

    public static Optional<Klient> najdi(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE k.id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(zRiadku(rs));
                }
                return Optional.empty();
            }
        }
    }

    public static List<Klient> zoznam(Connection c, Rola rola, String kluc, boolean zostupne) throws SQLException {
        // Názov stĺpca sa nedá viazať cez ?. Povolené sú len hodnoty z mapy.
        String stlpec = PORADIE.getOrDefault(kluc, "k.priezvisko");
        // Starší klient má skorší dátum narodenia.
        if ("vek".equals(kluc)) {
            zostupne = !zostupne;
        }
        String smer = "ASC";
        if (zostupne) {
            smer = "DESC";
        }

        String sql = SELECT;
        if (rola != null) {
            sql += " WHERE k.pristupove_prava=?";
        }
        sql += " ORDER BY " + stlpec + " " + smer + ", k.priezvisko, k.meno, k.id";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            if (rola != null) {
                ps.setString(1, rola.kod());
            }
            List<Klient> zoznam = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    zoznam.add(zRiadku(rs));
                }
            }
            return zoznam;
        }
    }

    public static int pridaj(Connection c, Klient k) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO klienti (meno, priezvisko, email, heslo, pristupove_prava)
                VALUES (?,?,?,?,?) RETURNING id
                """)) {
            ps.setString(1, k.meno());
            ps.setString(2, k.priezvisko());
            ps.setString(3, k.email());
            ps.setString(4, k.hashHesla());
            ps.setString(5, k.rola().kod());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public static void uprav(Connection c, Klient k) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE klienti SET meno=?, priezvisko=?, email=? WHERE id=?")) {
            ps.setString(1, k.meno());
            ps.setString(2, k.priezvisko());
            ps.setString(3, k.email());
            ps.setInt(4, k.id());
            ps.executeUpdate();
        }
    }

    /** Klienti zo staršej databázy nemusia mať riadok v tabuľke profily. */
    public static void ulozProfil(Connection c, int id, Klient k) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO profily (id_klienta, datum_narodenia, adresa, telefon)
                VALUES (?,?,?,?) ON CONFLICT(id_klienta) DO UPDATE SET
                datum_narodenia=excluded.datum_narodenia, adresa=excluded.adresa, telefon=excluded.telefon
                """)) {
            ps.setInt(1, id);
            if (k.datumNarodenia() == null) {
                ps.setNull(2, Types.VARCHAR);
            } else {
                ps.setString(2, k.datumNarodenia().toString());
            }
            ps.setString(3, k.adresa());
            ps.setString(4, k.telefon());
            ps.executeUpdate();
        }
    }

    public static void zmaz(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM klienti WHERE id=?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }
}
