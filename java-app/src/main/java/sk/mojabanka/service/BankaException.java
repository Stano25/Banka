package sk.mojabanka.service;

/** Chyba, ktorej text je určený priamo používateľovi. */
public class BankaException extends RuntimeException {
    public BankaException(String sprava) { super(sprava); }
}
