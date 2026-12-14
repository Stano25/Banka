package sk.mojabanka.model;

import java.math.BigDecimal;

/** Riadok tabuľky ucty spolu s menom majiteľa. */
public record Ucet(String cisloUctu, int idMajitela, TypUctu typ, BigDecimal zostatok, BigDecimal urok,
                   BigDecimal limitPrecerpania, BigDecimal urokVMinuse, String menoMajitela) {

    public boolean jeMinus() { return typ == TypUctu.MINUS; }
}
