package sk.mojabanka.db;

import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/** Spoločná databáza pre desktop a web. Každé spojenie kontroluje cudzie kľúče. */
public final class Databaza {
    private final Path cesta;
    private final Properties vlastnosti;

    public Databaza(Path cesta) {
        this.cesta = cesta.toAbsolutePath().normalize();
        SQLiteConfig cfg = new SQLiteConfig();
        cfg.enforceForeignKeys(true);
        cfg.setBusyTimeout(5000);
        // Zápis získa zámok pred čítaním zostatku, aj keď súčasne beží Flask.
        cfg.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        vlastnosti = cfg.toProperties();
    }

    public static Databaza najdi() {
        String zadana = System.getProperty("banka.db", System.getenv("BANKA_DB"));
        if (zadana != null && !zadana.isBlank()) {
            return new Databaza(Path.of(zadana));
        }

        // Funguje z koreňa projektu, z java-app aj z adresárov IDE v projekte.
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path sql = dir.resolve("sql-database");
            if (Files.isRegularFile(sql.resolve("databaza.sql"))) {
                return new Databaza(sql.resolve("bank.db"));
            }
        }
        throw new IllegalStateException("Spustite aplikáciu z projektu alebo nastavte cestu BANKA_DB.");
    }

    public Path cesta() { return cesta; }

    public Connection spojenie() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + cesta, vlastnosti);
    }

    private static String skript(String nazov) throws IOException {
        // Maven kopíruje oba súbory z priečinka sql-database do classpath.
        try (InputStream vstup = Databaza.class.getResourceAsStream("/" + nazov)) {
            if (vstup == null) {
                throw new IOException("Chýba " + nazov + ". Spustite mvn compile.");
            }
            return new String(vstup.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public void zabezpecSchemu() {
        try {
            Files.createDirectories(cesta.getParent());
            try (Connection c = spojenie(); Statement s = c.createStatement()) {
                c.setAutoCommit(false);
                // SQLite JDBC vykoná celý súbor cez executeUpdate. Obsahuje iba pevné SQL.
                s.executeUpdate(skript("databaza.sql"));
                boolean prazdna;
                try (ResultSet rs = s.executeQuery("SELECT 1 FROM klienti LIMIT 1")) {
                    prazdna = !rs.next();
                }
                if (prazdna) {
                    s.executeUpdate(skript("demo.sql"));
                }
                c.commit();
            }
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("Chyba pri príprave databázy " + cesta + ": " + e.getMessage(), e);
        }
    }
}
