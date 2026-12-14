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
