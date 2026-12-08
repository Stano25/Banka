package sk.mojabanka.model;

import sk.mojabanka.db.DatabaseManager;

public class UcetDoMinusu extends Ucet {
    private double limitPrecerpania; // kladne cislo, napr. 500.0 znamena povoleny minus do -500.0 EUR
    private double urokVMinuse;      // v percentach, napr. 12.0 znamena 12.0 %

    public UcetDoMinusu(String cisloUctu, int idMajitela, double zostatok, double urok,
                        double limitPrecerpania, double urokVMinuse) {
        super(cisloUctu, idMajitela, Math.max(0, zostatok), urok);
        if (limitPrecerpania < 0) {
            throw new IllegalArgumentException("Limit precerpania nemoze byt zaporny.");
        }
        if (zostatok < -limitPrecerpania) {
            throw new IllegalArgumentException("Zostatok prekracuje limit povoleneho precerpania.");
        }
        this.zostatok = zostatok;
        this.limitPrecerpania = limitPrecerpania;
        this.urokVMinuse = urokVMinuse;
    }

    /** Zaúčtovaný úrok môže zvýšiť dlh nad limit povolený pri výbere. */
    public static UcetDoMinusu zDatabazy(String cisloUctu, int idMajitela, double zostatok,
                                         double urok, double limit, double urokVMinuse) {
        UcetDoMinusu ucet = new UcetDoMinusu(cisloUctu, idMajitela, 0, urok, limit, urokVMinuse);
        ucet.zostatok = zostatok;
        return ucet;
    }

    public double getLimitPrecerpania() { return limitPrecerpania; }
    public void setLimitPrecerpania(double limitPrecerpania) {
        this.limitPrecerpania = limitPrecerpania;
        DatabaseManager.aktualizujUcet(this);
    }

    public double getUrokVMinuse() { return urokVMinuse; }
    public void setUrokVMinuse(double urokVMinuse) {
        this.urokVMinuse = urokVMinuse;
        DatabaseManager.aktualizujUcet(this);
    }

    @Override
    public void vyber(double suma, Klient ziadatel) {
        if (ziadatel == null || ziadatel.getId() != this.idMajitela) {
            throw new SecurityException("Vyber moze vykonat iba majitel tohto uctu!");
        }
        if (suma <= 0) {
            throw new IllegalArgumentException("Suma vyberu musi byt kladna.");
        }
        if (this.zostatok - suma < -this.limitPrecerpania) {
            throw new IllegalStateException(String.format(
                    "Prekroceny limit povoleneho precerpania (max. disponibilny zostatok: %.2f EUR).",
                    this.zostatok + this.limitPrecerpania));
        }
        this.zostatok -= suma;
        DatabaseManager.aktualizujUcet(this);
    }

    @Override
    public void zapocitajUrok() {
        if (this.zostatok >= 0) {
            super.zapocitajUrok(); // vyuzitie dedicnosti pre kladny zostatok
        } else {
            // pri zapornom zostatku sa odpocita urok v minuse (dlh sa zvysi)
            this.zostatok -= Math.abs(this.zostatok) * (this.urokVMinuse / 100.0);
            DatabaseManager.aktualizujUcet(this);
        }
    }

    @Override
    public String toString() {
        return super.toString().replace("Bezny Ucet", "Ucet do minusu") +
                String.format(" | Limit precerpania: %.2f EUR | Urok v minuse: %.2f %%",
                        limitPrecerpania, urokVMinuse);
    }
}
