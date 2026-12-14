package sk.mojabanka.db;

import org.sqlite.SQLiteConfig;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/**
 * Pripojenie k spoločnej SQLite databáze (sql-database/bank.db), ktorú používa aj Python web.
 * Cestu možno zadať cez -Dbanka.db=... alebo premennú prostredia BANKA_DB, inak sa hľadá
 * sql-database/bank.db v aktuálnom priečinku a jeho rodičoch.
 */
public final class Databaza {
    private static final String SCHEMA = """
            CREATE TABLE IF NOT EXISTS klienti (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                meno TEXT NOT NULL,
                priezvisko TEXT NOT NULL,
                email TEXT NOT NULL UNIQUE,
                heslo TEXT NOT NULL,
                pristupove_prava TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS ucty (
                cislo_uctu TEXT PRIMARY KEY,
                id_majitela INTEGER NOT NULL REFERENCES klienti(id) ON DELETE CASCADE,
                typ_uctu TEXT NOT NULL,
                zostatok REAL NOT NULL,
                urok REAL NOT NULL,
                limit_precerpania REAL DEFAULT 0,
                urok_v_minuse REAL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS profily (
                id_klienta INTEGER PRIMARY KEY REFERENCES klienti(id) ON DELETE CASCADE,
                datum_narodenia TEXT,
                adresa TEXT,
                telefon TEXT
            );
            CREATE TABLE IF NOT EXISTS vykonane_pokyny (
                token TEXT PRIMARY KEY NOT NULL
            );
            """;

    private final Path cesta;
    private final Properties vlastnosti;

    public Databaza(Path cesta) {
        this.cesta = cesta.toAbsolutePath().normalize();
        SQLiteConfig cfg = new SQLiteConfig();
        cfg.enforceForeignKeys(true);          // ako PRAGMA foreign_keys = ON vo webe
        cfg.setBusyTimeout(5000);              // web aj Java môžu bežať naraz
        cfg.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        this.vlastnosti = cfg.toProperties();
    }

    /** Nájde súbor spoločnej databázy alebo vyhodí zrozumiteľnú chybu. */
    public static Databaza najdi() {
        String zadana = System.getProperty("banka.db", System.getenv("BANKA_DB"));
        if (zadana != null && !zadana.isBlank()) {
            Path p = Path.of(zadana);
            if (!Files.isRegularFile(p)) {
                throw new IllegalStateException("Databázový súbor neexistuje: " + p.toAbsolutePath());
            }
            return new Databaza(p);
        }
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParent()) {
            Path kandidat = dir.resolve("sql-database").resolve("bank.db");
            if (Files.isRegularFile(kandidat)) return new Databaza(kandidat);
        }
        throw new IllegalStateException("Nenašiel som súbor sql-database/bank.db.\n"
                + "Spustite najprv 'python naplnenie.py' v priečinku python-web, alebo zadajte cestu "
                + "pomocou -Dbanka.db=/cesta/k/bank.db (resp. premennej BANKA_DB).");
    }

    public Path cesta() { return cesta; }

    public Connection spojenie() throws SQLException {
        return java.sql.DriverManager.getConnection("jdbc:sqlite:" + cesta, vlastnosti);
    }

    /** Vytvorí chýbajúce tabuľky (rovnaká schéma ako python-web/databaza.sql). */
    public void zabezpecSchemu() {
        try (Connection c = spojenie(); Statement s = c.createStatement()) {
            for (String prikaz : SCHEMA.split(";")) {
                if (!prikaz.isBlank()) s.execute(prikaz);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Databázu sa nepodarilo otvoriť: " + e.getMessage(), e);
        }
    }
}
