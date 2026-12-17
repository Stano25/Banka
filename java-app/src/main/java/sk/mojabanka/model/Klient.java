package sk.mojabanka.model;

import sk.mojabanka.db.Hesla;
import java.time.LocalDate;
import java.time.Period;

public class Klient {
    private final int id;
    private final Rola rola;
    private String meno, priezvisko, email, adresa, telefon;
    private LocalDate datumNarodenia;
    // Hash potrebuje iba nový klient pri zápise. Prehľady ho z databázy nečítajú.
    private String hashHesla;

    public Klient(int id, String meno, String priezvisko, String email, Rola rola,
                  LocalDate datumNarodenia, String adresa, String telefon) {
        this.id = id;
        this.rola = rola;
        setMeno(meno);
        setPriezvisko(priezvisko);
        setEmail(email);
        setDatumNarodenia(datumNarodenia);
        setAdresa(adresa);
        setTelefon(telefon);
    }

    public int id() { return id; }
    public Rola rola() { return rola; }
    public String meno() { return meno; }
    public String priezvisko() { return priezvisko; }
    public String email() { return email; }
    public String adresa() { return adresa; }
    public String telefon() { return telefon; }
    public LocalDate datumNarodenia() { return datumNarodenia; }
    public String hashHesla() { return hashHesla; }

    public void setMeno(String meno) { this.meno = meno; }
    public void setPriezvisko(String priezvisko) { this.priezvisko = priezvisko; }
    public void setEmail(String email) { this.email = email; }
    public void setAdresa(String adresa) { this.adresa = adresa; }
    public void setTelefon(String telefon) { this.telefon = telefon; }
    public void setDatumNarodenia(LocalDate datum) { datumNarodenia = datum; }
    public void setHeslo(String heslo) { hashHesla = Hesla.zahesluj(heslo); }

    public String celeMeno() { return meno + " " + priezvisko; }
    public boolean jeOperator() { return rola == Rola.OPERATOR; }
    public Integer vek() {
        if (datumNarodenia == null) {
            return null;
        }
        return Period.between(datumNarodenia, LocalDate.now()).getYears();
    }
    @Override public String toString() { return celeMeno() + " (" + email + ")"; }
}
