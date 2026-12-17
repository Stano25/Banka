package sk.mojabanka.model;

/** Rola klienta v stĺpci klienti.pristupove_prava (rovnaké kódy ako vo webe). */
public enum Rola {
    MAJITEL("majitel", "Majiteľ"),
    OPERATOR("operator", "Operátor");

    private final String kod;
    private final String popis;

    Rola(String kod, String popis) {
        this.kod = kod;
        this.popis = popis;
    }

    public String kod() { return kod; }

    public static Rola zKodu(String kod) {
        for (Rola r : values()) {
            if (r.kod.equalsIgnoreCase(kod.trim())) {
                return r;
            }
        }
        throw new IllegalArgumentException("Neplatná rola: " + kod);
    }

    @Override
    public String toString() { return popis; }
}
