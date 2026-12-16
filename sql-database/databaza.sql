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
-- Jedno odoslanie formulára zmení zostatok najviac raz.
CREATE TABLE IF NOT EXISTS vykonane_pokyny (
    token TEXT PRIMARY KEY NOT NULL
);

-- História zostane dostupná aj po zrušení účtu. Heslá sa do nej nekopírujú.
CREATE TABLE IF NOT EXISTS historia (
    id INTEGER PRIMARY KEY,
    cas TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    operacia TEXT NOT NULL,
    klient INTEGER,
    ucet TEXT,
    pred REAL,
    po REAL
);
CREATE TRIGGER IF NOT EXISTS novy_klient AFTER INSERT ON klienti BEGIN
    INSERT INTO historia(operacia, klient) VALUES ('pridanie klienta', NEW.id);
END;
CREATE TRIGGER IF NOT EXISTS zmena_klienta AFTER UPDATE ON klienti BEGIN
    INSERT INTO historia(operacia, klient) VALUES ('úprava klienta', NEW.id);
END;
CREATE TRIGGER IF NOT EXISTS zmazany_klient AFTER DELETE ON klienti BEGIN
    INSERT INTO historia(operacia, klient) VALUES ('zmazanie klienta', OLD.id);
END;
CREATE TRIGGER IF NOT EXISTS novy_ucet AFTER INSERT ON ucty BEGIN
    INSERT INTO historia(operacia, klient, ucet, po)
    VALUES ('otvorenie účtu', NEW.id_majitela, NEW.cislo_uctu, NEW.zostatok);
END;
CREATE TRIGGER IF NOT EXISTS zmena_uctu AFTER UPDATE OF
    id_majitela, typ_uctu, urok, limit_precerpania, urok_v_minuse ON ucty BEGIN
    INSERT INTO historia(operacia, klient, ucet)
    VALUES ('úprava účtu', NEW.id_majitela, NEW.cislo_uctu);
END;
CREATE TRIGGER IF NOT EXISTS zruseny_ucet AFTER DELETE ON ucty BEGIN
    INSERT INTO historia(operacia, klient, ucet, pred)
    VALUES ('zrušenie účtu', OLD.id_majitela, OLD.cislo_uctu, OLD.zostatok);
END;
