package sk.mojabanka.ui;

import sk.mojabanka.model.Klient;
import sk.mojabanka.service.BankaService;

/** Rozhranie hlavného okna, cez ktoré obrazovky navigujú a zobrazujú oznamy. */
public interface Okno {
    BankaService banka();

    /** Prihlásený klient alebo null. */
    Klient klient();

    void prihlaseny(Klient k);

    void odhlas();

    void domov();

    void detailUctu(String cisloUctu);

    void klienti();

    void detailKlienta(int id);

    void novyKlient();

    void upravKlienta(int id);

    void novyUcet();

    void upravUcet(String cislo);

    /** Oznam zobrazený hneď (napr. chyba vo formulári). */
    void oznam(String text, boolean chyba);

    /** Oznam, ktorý prežije najbližšiu navigáciu (ako flash vo webe). */
    void oznamPotom(String text, boolean chyba);
}
