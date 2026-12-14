package sk.mojabanka.service;

/** Zvolené číslo účtu už existuje; formulár má ponúknuť nové číslo. */
public class CisloObsadeneException extends BankaException {
    private static final long serialVersionUID = 1L;
    public CisloObsadeneException() {
        super("Číslo účtu je už obsadené. Skontrolujte nový návrh a potvrďte otvorenie účtu.");
    }
}
