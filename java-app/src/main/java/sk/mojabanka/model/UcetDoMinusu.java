package sk.mojabanka.model;

import java.math.BigDecimal;

public final class UcetDoMinusu extends Ucet {
    private final BigDecimal limit;
    private final BigDecimal urokMinus;

    public UcetDoMinusu(String cislo, int id, BigDecimal suma, BigDecimal urok,
                        BigDecimal limit, BigDecimal urokMinus, String meno) {
        super(cislo, id, suma, urok, meno);
        this.limit = limit;
        this.urokMinus = urokMinus;
    }

    @Override public TypUctu typ() { return TypUctu.MINUS; }
    @Override public BigDecimal limitPrecerpania() { return limit; }
    @Override public BigDecimal urokVMinuse() { return urokMinus; }

    @Override protected BigDecimal sadzba() {
        if (zostatok().signum() < 0) {
            return urokMinus;
        }
        return super.sadzba();
    }
}
