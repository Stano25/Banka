package sk.mojabanka.model;

import sk.mojabanka.db.DatabaseManager;

public class Ucet {
    protected String cisloUctu;
    protected int idMajitela;
    protected double zostatok;
    protected double urok; // v percentach, napr. 1.5 znamena 1.5 %

    public Ucet(String cisloUctu, int idMajitela, double zostatok, double urok) {
        if (cisloUctu == null || cisloUctu.isBlank()) {
            throw new IllegalArgumentException("Cislo uctu nesmie byt prazdne.");
        }
        if (zostatok < 0) {
            throw new IllegalArgumentException("Pociatocny zostatok bezneho uctu nemoze byt zaporny.");
        }
        this.cisloUctu = cisloUctu.trim();
        this.idMajitela = idMajitela;
        this.zostatok = zostatok;
        this.urok = urok;
    }

    public String getCisloUctu() { return cisloUctu; }
    public int getIdMajitela() { return idMajitela; }
    public double getZostatok() { return zostatok; }
    public double getUrok() { return urok; }

    public void setZostatok(double zostatok) {
        this.zostatok = zostatok;
        DatabaseManager.aktualizujUcet(this);
    }

    public void setUrok(double urok) {
        this.urok = urok;
        DatabaseManager.aktualizujUcet(this);
    }

    /**
     * Vklad na ucet moze robit hocikto (aj neprihlaseny uzivatel).
     */
    public void vklad(double suma) {
        if (suma <= 0) {
            throw new IllegalArgumentException("Suma vkladu musi byt kladna.");
        }
        this.zostatok += suma;
        DatabaseManager.aktualizujUcet(this);
    }

    /**
     * Vyber moze robit iba majitel uctu.
     */
    public void vyber(double suma, Klient ziadatel) {
        if (ziadatel == null || ziadatel.getId() != this.idMajitela) {
            throw new SecurityException("Vyber moze vykonat iba majitel tohto uctu!");
        }
        if (suma <= 0) {
            throw new IllegalArgumentException("Suma vyberu musi byt kladna.");
        }
        if (suma > this.zostatok) {
            throw new IllegalStateException("Nedostatok financnych prostriedkov na ucte.");
        }
        this.zostatok -= suma;
        DatabaseManager.aktualizujUcet(this);
    }

    /**
     * Zapocita kladny urok, ak je zostatok kladny.
     */
    public void zapocitajUrok() {
        if (this.zostatok > 0 && this.urok != 0) {
            this.zostatok += this.zostatok * (this.urok / 100.0);
            DatabaseManager.aktualizujUcet(this);
        }
    }

    /**
     * Zistit akejkolvek informacie o ucte moze iba majitel alebo operator v banke.
     */
    public String zistiInformacie(Klient ziadatel) {
        if (ziadatel == null || (!ziadatel.jeOperator() && ziadatel.getId() != this.idMajitela)) {
            throw new SecurityException("Pristup zamietnuty: Informacie o ucte vidi iba majitel alebo operator.");
        }
        return this.toString();
    }

    /**
     * Vytvorit ucet moze iba operator v banke.
     */
    public static void vytvorUcet(Ucet novyUcet, Klient ziadatel) {
        if (ziadatel == null || !ziadatel.jeOperator()) {
            throw new SecurityException("Vytvorit ucet moze iba operator v banke!");
        }
        DatabaseManager.pridajUcet(novyUcet);
    }

    /**
     * Zrusit ucet moze iba operator v banke.
     */
    public static void zrusUcet(String cisloUctu, Klient ziadatel) {
        if (ziadatel == null || !ziadatel.jeOperator()) {
            throw new SecurityException("Zrusit ucet moze iba operator v banke!");
        }
        DatabaseManager.zmazUcet(cisloUctu);
    }

    @Override
    public String toString() {
        return String.format("Bezny Ucet [%s] | Majitel ID: %d | Zostatok: %.2f EUR | Urok: %.2f %%",
                cisloUctu, idMajitela, zostatok, urok);
    }
}
