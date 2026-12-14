package sk.mojabanka.service;

/** Zvolené číslo účtu už existuje; formulár má ponúknuť nové číslo. */
public class CisloObsadeneException extends BankaException {
    public CisloObsadeneException() {
        super("Číslo účtu je už obsadené. Skontrolujte nový návrh a potvrďte otvorenie účtu.");
    }
}
