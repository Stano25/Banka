package sk.mojabanka.model;

/** Typ účtu v stĺpci ucty.typ_uctu (BEZNY / MINUS). */
public enum TypUctu {
    BEZNY("Bežný účet"),
    MINUS("Účet s prečerpaním");

    private final String popis;

    TypUctu(String popis) { this.popis = popis; }

    @Override
    public String toString() { return popis; }
}
