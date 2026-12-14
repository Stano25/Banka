package sk.mojabanka.service;

/** Chyba, ktorej text je určený priamo používateľovi. */
public class BankaException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public BankaException(String sprava) { super(sprava); }
}
