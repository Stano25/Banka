package sk.mojabanka.model;

public enum Rola {
    MAJITEL("majitel"),
    OPERATOR("operator");

    private final String nazov;

    Rola(String nazov) {
        this.nazov = nazov;
    }

    public String getNazov() {
        return nazov;
    }

    public static Rola fromString(String text) {
        for (Rola r : Rola.values()) {
            if (r.nazov.equalsIgnoreCase(text.trim())) {
                return r;
            }
        }
        throw new IllegalArgumentException("Neplatna rola: " + text);
    }
}
