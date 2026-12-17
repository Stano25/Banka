package sk.mojabanka.model;

import sk.mojabanka.service.BankaException;
import java.math.BigDecimal;
import java.math.RoundingMode;

public class Ucet {
    private final String cisloUctu;
    private final int idMajitela;
    private final String menoMajitela;
    private final BigDecimal urok;
    private BigDecimal zostatok;

    public Ucet(String cislo, int id, BigDecimal suma, BigDecimal urok, String meno) {
        this.cisloUctu = cislo;
        this.idMajitela = id;
        this.zostatok = suma;
        this.urok = urok;
        this.menoMajitela = meno;
    }

    public static Ucet vytvor(String cislo, int id, TypUctu typ, BigDecimal suma, BigDecimal urok,
                              BigDecimal limit, BigDecimal urokMinus, String meno) {
        if (typ == TypUctu.MINUS) {
            return new UcetDoMinusu(cislo, id, suma, urok, limit, urokMinus, meno);
        }
        return new Ucet(cislo, id, suma, urok, meno);
    }

    public String cisloUctu() { return cisloUctu; }
    public int idMajitela() { return idMajitela; }
    public String menoMajitela() { return menoMajitela; }
    public BigDecimal zostatok() { return zostatok; }
    public BigDecimal urok() { return urok; }
    public TypUctu typ() { return TypUctu.BEZNY; }
    public boolean jeMinus() { return typ() == TypUctu.MINUS; }
    public BigDecimal limitPrecerpania() { return BigDecimal.ZERO; }
    public BigDecimal urokVMinuse() { return BigDecimal.ZERO; }
    protected BigDecimal sadzba() { return urok; }

    private void overSumu(BigDecimal suma) {
        if (suma == null || suma.signum() <= 0) {
            throw new BankaException("Suma musí byť väčšia ako nula.");
        }
        if (suma.scale() > 2 || suma.precision() - suma.scale() > 10) {
            throw new BankaException("Skontrolujte veľkosť sumy a počet desatinných miest.");
        }
    }

    private void nastavZostatok(BigDecimal suma) {
        BigDecimal centy = suma.setScale(2, RoundingMode.HALF_UP);
        if (centy.abs().compareTo(BigDecimal.TEN.pow(13)) >= 0) {
            throw new BankaException("Výsledný zostatok je mimo podporovaného rozsahu.");
        }
        zostatok = centy;
    }

    public void vklad(BigDecimal suma) {
        overSumu(suma);
        nastavZostatok(zostatok.add(suma));
    }

    public void vyber(Klient klient, BigDecimal suma) {
        if (klient == null || klient.jeOperator() || klient.id() != idMajitela) {
            throw new BankaException("Výber môže vykonať iba majiteľ účtu.");
        }
        overSumu(suma);
        BigDecimal novy = zostatok.subtract(suma);
        if (novy.compareTo(limitPrecerpania().negate()) < 0) {
            throw new BankaException("Na účte nie je dostatok disponibilných prostriedkov.");
        }
        nastavZostatok(novy);
    }

    public void zapocitajUrok() {
        nastavZostatok(zostatok.multiply(BigDecimal.ONE.add(sadzba().movePointLeft(2))));
    }

    @Override public String toString() {
        return cisloUctu + " (" + typ() + ") " + zostatok.toPlainString() + " €";
    }
}
