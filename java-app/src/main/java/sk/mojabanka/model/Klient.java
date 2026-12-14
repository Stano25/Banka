package sk.mojabanka.model;

import java.time.LocalDate;

/** Klient banky vrátane údajov z tabuľky profily. Heslo sa v modeli nikdy nenosí. */
public record Klient(int id, String meno, String priezvisko, String email, Rola rola,
                     LocalDate datumNarodenia, String adresa, String telefon) {

    public String celeMeno() { return meno + " " + priezvisko; }

    public boolean jeOperator() { return rola == Rola.OPERATOR; }

    public Integer vek() {
        if (datumNarodenia == null) return null;
        return java.time.Period.between(datumNarodenia, LocalDate.now()).getYears();
    }
}
