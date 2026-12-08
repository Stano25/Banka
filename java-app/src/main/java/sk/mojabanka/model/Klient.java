package sk.mojabanka.model;

import sk.mojabanka.db.DatabaseManager;

public class Klient {
    private int id;
    private String meno;
    private String priezvisko;
    private String email; // prihlasovacie meno
    private String heslo;
    private Rola pristupovePrava;

    public Klient(int id, String meno, String priezvisko, String email, String heslo, Rola pristupovePrava) {
        this.id = id;
        this.meno = meno;
        this.priezvisko = priezvisko;
        this.email = email;
        this.heslo = heslo;
        this.pristupovePrava = pristupovePrava;
    }

    public Klient(String meno, String priezvisko, String email, String heslo, Rola pristupovePrava) {
        this(0, meno, priezvisko, email, Hesla.hash(heslo), pristupovePrava);
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getMeno() { return meno; }
    public void setMeno(String meno) {
        this.meno = meno;
        if (this.id > 0) DatabaseManager.aktualizujKlienta(this);
    }

    public String getPriezvisko() { return priezvisko; }
    public void setPriezvisko(String priezvisko) {
        this.priezvisko = priezvisko;
        if (this.id > 0) DatabaseManager.aktualizujKlienta(this);
    }

    public String getEmail() { return email; }
    public void setEmail(String email) {
        this.email = email;
        if (this.id > 0) DatabaseManager.aktualizujKlienta(this);
    }

    public String getHeslo() { return heslo; }
    public void setHeslo(String heslo) {
        this.heslo = Hesla.hash(heslo);
        if (this.id > 0) DatabaseManager.aktualizujKlienta(this);
    }

    public Rola getPristupovePrava() { return pristupovePrava; }
    public void setPristupovePrava(Rola pristupovePrava) {
        this.pristupovePrava = pristupovePrava;
        if (this.id > 0) DatabaseManager.aktualizujKlienta(this);
    }

    public boolean jeOperator() {
        return this.pristupovePrava == Rola.OPERATOR;
    }

    @Override
    public String toString() {
        return "Klient{" +
                "id=" + id +
                ", meno='" + meno + '\'' +
                ", priezvisko='" + priezvisko + '\'' +
                ", email='" + email + '\'' +
                ", prava=" + pristupovePrava.getNazov() +
                '}';
    }
}
