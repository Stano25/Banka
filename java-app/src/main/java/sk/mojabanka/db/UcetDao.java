package sk.mojabanka.db;

import sk.mojabanka.model.TypUctu;
import sk.mojabanka.model.Ucet;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Všetky metódy používajú spojenie svojej transakcie v BankaService. */
public final class UcetDao {
    private UcetDao() { }

    private static final String SELECT = """
            SELECT u.*, k.meno, k.priezvisko FROM ucty u
            JOIN klienti k ON k.id = u.id_majitela
            """;

    private static Ucet zRiadku(ResultSet rs) throws SQLException {
        return Ucet.vytvor(rs.getString("cislo_uctu"), rs.getInt("id_majitela"),
                TypUctu.valueOf(rs.getString("typ_uctu")),
                BigDecimal.valueOf(rs.getDouble("zostatok")), BigDecimal.valueOf(rs.getDouble("urok")),
                BigDecimal.valueOf(rs.getDouble("limit_precerpania")), BigDecimal.valueOf(rs.getDouble("urok_v_minuse")),
                rs.getString("meno") + " " + rs.getString("priezvisko"));
    }

    public static Optional<Ucet> najdi(Connection c, String cislo) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE cislo_uctu=?")) {
            ps.setString(1, cislo);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(zRiadku(rs));
                }
                return Optional.empty();
            }
        }
    }

    /** Pri null sa načítajú všetky účty. Oprávnenie kontroluje služba. */
    public static List<Ucet> zoznam(Connection c, Integer majitel) throws SQLException {
        String sql = SELECT;
        if (majitel != null) {
            sql += " WHERE id_majitela=?";
        }
        sql += " ORDER BY cislo_uctu";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            if (majitel != null) {
                ps.setInt(1, majitel);
            }
            List<Ucet> zoznam = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    zoznam.add(zRiadku(rs));
                }
            }
            return zoznam;
        }
    }

    /** Pri úprave sa zostatok ani číslo účtu nikdy neprepisujú údajmi z formulára. */
    public static void uloz(Connection c, Ucet u, boolean novy) throws SQLException {
        String sql;
        if (novy) {
            sql = """
                    INSERT INTO ucty (id_majitela, typ_uctu, urok, limit_precerpania, urok_v_minuse, cislo_uctu, zostatok)
                    VALUES (?,?,?,?,?,?,?)
                    """;
        } else {
            sql = """
                    UPDATE ucty SET id_majitela=?, typ_uctu=?, urok=?, limit_precerpania=?, urok_v_minuse=?
                    WHERE cislo_uctu=?
                    """;
        }
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, u.idMajitela());
            ps.setString(2, u.typ().name());
            ps.setBigDecimal(3, u.urok());
            ps.setBigDecimal(4, u.limitPrecerpania());
            ps.setBigDecimal(5, u.urokVMinuse());
            ps.setString(6, u.cisloUctu());
            if (novy) {
                ps.setBigDecimal(7, u.zostatok());
            }
            ps.executeUpdate();
        }
    }

    public static void zapisPohyb(Connection c, Ucet u, String operacia) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO historia(operacia, klient, ucet, pred, po)
                SELECT ?, id_majitela, cislo_uctu, zostatok, ? FROM ucty WHERE cislo_uctu=?
                """)) {
            ps.setString(1, operacia);
            ps.setBigDecimal(2, u.zostatok());
            ps.setString(3, u.cisloUctu());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("UPDATE ucty SET zostatok=? WHERE cislo_uctu=?")) {
            ps.setBigDecimal(1, u.zostatok());
            ps.setString(2, u.cisloUctu());
            ps.executeUpdate();
        }
    }

    public static boolean zrus(Connection c, String cislo) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM ucty WHERE cislo_uctu=?")) {
            ps.setString(1, cislo);
            return ps.executeUpdate() == 1;
        }
    }

    /** Formát SK + 14 číslic. Ak je najvyššie číslo obsadené, hľadáme prvú medzeru. */
    public static String dalsieCislo(Connection c) throws SQLException {
        String vzor = "SK" + "[0-9]".repeat(14);
        String posledne = null;
        try (PreparedStatement ps = c.prepareStatement("SELECT MAX(cislo_uctu) FROM ucty WHERE cislo_uctu GLOB ?")) {
            ps.setString(1, vzor);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    posledne = rs.getString(1);
                }
            }
        }
        if (posledne == null) {
            return "SK10000000000001";
        }
        if (!posledne.equals("SK99999999999999")) {
            return String.format(Locale.ROOT, "SK%014d", Long.parseLong(posledne.substring(2)) + 1);
        }
        long kandidat = 1;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT cislo_uctu FROM ucty WHERE cislo_uctu GLOB ? ORDER BY cislo_uctu")) {
            ps.setString(1, vzor);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long hodnota = Long.parseLong(rs.getString(1).substring(2));
                    if (hodnota > kandidat) {
                        break;
                    }
                    if (hodnota == kandidat) {
                        kandidat++;
                    }
                }
            }
        }
        if (kandidat >= 100_000_000_000_000L) {
            return "";
        }
        return String.format(Locale.ROOT, "SK%014d", kandidat);
    }
}
