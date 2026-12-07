package sk.mojabanka.db;

import sk.mojabanka.model.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DatabaseManager {
    private static final String DB_URL = resolveDbUrl();

    private static String resolveDbUrl() {
        java.io.File fromJavaApp = new java.io.File("../sql-database/bank.db");
        if (fromJavaApp.getParentFile() != null && fromJavaApp.getParentFile().exists()) {
            return "jdbc:sqlite:../sql-database/bank.db";
        }
        java.io.File fromRoot = new java.io.File("sql-database/bank.db");
        if (fromRoot.getParentFile() != null && fromRoot.getParentFile().exists()) {
            return "jdbc:sqlite:sql-database/bank.db";
        }
        return "jdbc:sqlite:bank.db";
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    public static void inicializujDatabazu() {
        String sqlKlienti = """
                CREATE TABLE IF NOT EXISTS klienti (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    meno TEXT NOT NULL,
                    priezvisko TEXT NOT NULL,
                    email TEXT NOT NULL UNIQUE,
                    heslo TEXT NOT NULL,
                    pristupove_prava TEXT NOT NULL
                );
                """;

        String sqlUcty = """
                CREATE TABLE IF NOT EXISTS ucty (
                    cislo_uctu TEXT PRIMARY KEY,
                    id_majitela INTEGER NOT NULL,
                    typ_uctu TEXT NOT NULL,
                    zostatok REAL NOT NULL,
                    urok REAL NOT NULL,
                    limit_precerpania REAL DEFAULT 0,
                    urok_v_minuse REAL DEFAULT 0,
                    FOREIGN KEY (id_majitela) REFERENCES klienti(id) ON DELETE CASCADE
                );
                """;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            stmt.execute(sqlKlienti);
            stmt.execute(sqlUcty);

            // Vytvorenie predvoleneho operatora, ak databaza este nema ziadneho operatora
            if (najdiKlientaPodlaEmailu("operator@banka.sk") == null) {
                Klient admin = new Klient("Admin", "Bankar", "operator@banka.sk", "admin123", Rola.OPERATOR);
                pridajKlienta(admin);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri inicializacii SQLite databazy: " + e.getMessage(), e);
        }
    }

    // --- OPERACIE S KLIENTMI ---

    public static Klient pridajKlienta(Klient klient) {
        String sql = "INSERT INTO klienti (meno, priezvisko, email, heslo, pristupove_prava) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, klient.getMeno());
            pstmt.setString(2, klient.getPriezvisko());
            pstmt.setString(3, klient.getEmail().trim().toLowerCase());
            pstmt.setString(4, klient.getHeslo());
            pstmt.setString(5, klient.getPristupovePrava().getNazov());
            pstmt.executeUpdate();

            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    klient.setId(rs.getInt(1));
                }
            }
            return klient;
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri pridavani klienta (mozno duplicitny email): " + e.getMessage(), e);
        }
    }

    public static void aktualizujKlienta(Klient klient) {
        String sql = "UPDATE klienti SET meno = ?, priezvisko = ?, email = ?, heslo = ?, pristupove_prava = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, klient.getMeno());
            pstmt.setString(2, klient.getPriezvisko());
            pstmt.setString(3, klient.getEmail());
            pstmt.setString(4, klient.getHeslo());
            pstmt.setString(5, klient.getPristupovePrava().getNazov());
            pstmt.setInt(6, klient.getId());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri aktualizacii klienta: " + e.getMessage(), e);
        }
    }

    public static void zmazKlienta(int idKlienta) {
        String sql = "DELETE FROM klienti WHERE id = ?";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            pstmt.setInt(1, idKlienta);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri mazani klienta: " + e.getMessage(), e);
        }
    }

    public static Klient prihlasKlienta(String email, String heslo) {
        if (email == null || heslo == null) return null;
        String sql = "SELECT * FROM klienti WHERE LOWER(email) = LOWER(?) AND heslo = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, email.trim());
            pstmt.setString(2, heslo);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapujKlienta(rs);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri prihlasovani: " + e.getMessage(), e);
        }
        return null;
    }

    public static Klient najdiKlientaPodlaEmailu(String email) {
        String sql = "SELECT * FROM klienti WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, email.trim());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapujKlienta(rs);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri hladani klienta: " + e.getMessage(), e);
        }
        return null;
    }

    public static List<Klient> nacitajVsetkychKlientov() {
        List<Klient> zoznam = new ArrayList<>();
        String sql = "SELECT * FROM klienti ORDER BY id";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                zoznam.add(mapujKlienta(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri nacitani klientov: " + e.getMessage(), e);
        }
        return zoznam;
    }

    private static Klient mapujKlienta(ResultSet rs) throws SQLException {
        return new Klient(
                rs.getInt("id"),
                rs.getString("meno"),
                rs.getString("priezvisko"),
                rs.getString("email"),
                rs.getString("heslo"),
                Rola.fromString(rs.getString("pristupove_prava"))
        );
    }

    // --- OPERACIE S UCTAMI ---

    public static void pridajUcet(Ucet ucet) {
        String sql = """
                INSERT INTO ucty (cislo_uctu, id_majitela, typ_uctu, zostatok, urok, limit_precerpania, urok_v_minuse)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, ucet.getCisloUctu());
            pstmt.setInt(2, ucet.getIdMajitela());
            if (ucet instanceof UcetDoMinusu udm) {
                pstmt.setString(3, "MINUS");
                pstmt.setDouble(4, udm.getZostatok());
                pstmt.setDouble(5, udm.getUrok());
                pstmt.setDouble(6, udm.getLimitPrecerpania());
                pstmt.setDouble(7, udm.getUrokVMinuse());
            } else {
                pstmt.setString(3, "BEZNY");
                pstmt.setDouble(4, ucet.getZostatok());
                pstmt.setDouble(5, ucet.getUrok());
                pstmt.setDouble(6, 0.0);
                pstmt.setDouble(7, 0.0);
            }
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri pridavani uctu (skontroluj cislo uctu alebo ID majitela): " + e.getMessage(), e);
        }
    }

    public static void aktualizujUcet(Ucet ucet) {
        String sql = """
                UPDATE ucty
                SET zostatok = ?, urok = ?, limit_precerpania = ?, urok_v_minuse = ?
                WHERE cislo_uctu = ?
                """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setDouble(1, ucet.getZostatok());
            pstmt.setDouble(2, ucet.getUrok());
            if (ucet instanceof UcetDoMinusu udm) {
                pstmt.setDouble(3, udm.getLimitPrecerpania());
                pstmt.setDouble(4, udm.getUrokVMinuse());
            } else {
                pstmt.setDouble(3, 0.0);
                pstmt.setDouble(4, 0.0);
            }
            pstmt.setString(5, ucet.getCisloUctu());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri aktualizacii uctu v DB: " + e.getMessage(), e);
        }
    }

    public static void zmazUcet(String cisloUctu) {
        String sql = "DELETE FROM ucty WHERE cislo_uctu = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, cisloUctu);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri mazani uctu: " + e.getMessage(), e);
        }
    }

    public static Ucet najdiUcet(String cisloUctu) {
        String sql = "SELECT * FROM ucty WHERE cislo_uctu = ?";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, cisloUctu.trim());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapujUcet(rs);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri hladani uctu: " + e.getMessage(), e);
        }
        return null;
    }

    public static List<Ucet> nacitajVsetkyUcty() {
        List<Ucet> zoznam = new ArrayList<>();
        String sql = "SELECT * FROM ucty ORDER BY cislo_uctu";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                zoznam.add(mapujUcet(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri nacitani uctov: " + e.getMessage(), e);
        }
        return zoznam;
    }

    public static List<Ucet> nacitajUctyMajitela(int idMajitela) {
        List<Ucet> zoznam = new ArrayList<>();
        String sql = "SELECT * FROM ucty WHERE id_majitela = ? ORDER BY cislo_uctu";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, idMajitela);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    zoznam.add(mapujUcet(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Chyba pri nacitani uctov majitela: " + e.getMessage(), e);
        }
        return zoznam;
    }

    private static Ucet mapujUcet(ResultSet rs) throws SQLException {
        String cislo = rs.getString("cislo_uctu");
        int idMajitela = rs.getInt("id_majitela");
        String typ = rs.getString("typ_uctu");
        double zostatok = rs.getDouble("zostatok");
        double urok = rs.getDouble("urok");

        if ("MINUS".equalsIgnoreCase(typ)) {
            double limit = rs.getDouble("limit_precerpania");
            double urokMinus = rs.getDouble("urok_v_minuse");
            return new UcetDoMinusu(cislo, idMajitela, zostatok, urok, limit, urokMinus);
        }
        return new Ucet(cislo, idMajitela, zostatok, urok);
    }
}
