package sk.mojabanka.console;

import sk.mojabanka.db.Databaza;
import sk.mojabanka.model.*;
import sk.mojabanka.service.*;

import java.math.BigDecimal;
import java.nio.file.Path;

/**
 * Konzolový test servisnej vrstvy. Spustite nad KOPIOU databázy:
 *   java -Dbanka.db=/tmp/kopia.db -cp ... sk.mojabanka.console.OverenieSluzby
 * Vypíše "OK"/"CHYBA" pre každú kontrolu a skončí s kódom 1, ak niečo zlyhalo.
 */
public class OverenieSluzby {
    static int chyby = 0;

    static void over(String popis, boolean podmienka) {
        System.out.println((podmienka ? "OK     " : "CHYBA  ") + popis);
        if (!podmienka) chyby++;
    }

    static void ocakavajChybu(String popis, Runnable r) {
        try { r.run(); over(popis + " (mala zlyhať)", false); }
        catch (BankaException e) { over(popis + " -> " + e.getMessage(), true); }
    }

    static BigDecimal d(String s) { return new BigDecimal(s); }

    public static void main(String[] args) {
        BankaService b = new BankaService(Databaza.najdi());
        Klient op = b.prihlas("OPERATOR@banka.sk", "admin123").orElse(null);
        over("prihlásenie operátora (hash z Pythonu, e-mail bez ohľadu na veľkosť písmen)", op != null && op.jeOperator());
        over("nesprávne heslo", b.prihlas("operator@banka.sk", "zle").isEmpty());
        Klient eva = b.prihlas("eva.mala@test.sk", "heslo2").orElseThrow();
        Klient jan = b.prihlas("jan.novak@test.sk", "heslo1").orElseThrow();

        int id = b.pridajKlienta(op, new BankaService.NovyKlient("Test", "Java", "Test.Java@test.sk", "tajne",
                Rola.MAJITEL, "2000-01-31", "Ulica 1", "+421 900 000 000"));
        over("klient pridaný, ID " + id, id > 0);
        over("prihlásenie nového klienta (e-mail uložený malými)", b.prihlas("test.java@test.sk", "tajne").isPresent());
        ocakavajChybu("duplicitný e-mail", () -> b.pridajKlienta(op, new BankaService.NovyKlient("A", "B",
                "test.java@test.sk", "x", Rola.MAJITEL, "", "", "")));
        ocakavajChybu("budúci dátum narodenia", () -> b.pridajKlienta(op, new BankaService.NovyKlient("A", "B",
                "iny@test.sk", "x", Rola.MAJITEL, "2999-01-01", "", "")));
        ocakavajChybu("klient nie je operátor", () -> b.pridajKlienta(eva, new BankaService.NovyKlient("A", "B",
                "iny@test.sk", "x", Rola.MAJITEL, "", "", "")));

        String cislo = b.dalsieCisloUctu();
        System.out.println("       navrhnuté číslo účtu: " + cislo);
        b.otvorUcet(op, new BankaService.NovyUcet(cislo, id, TypUctu.MINUS, "100", "1,5", "300", "10"));
        ocakavajChybu("obsadené číslo účtu", () -> {
            try { b.otvorUcet(op, new BankaService.NovyUcet(cislo, id, TypUctu.BEZNY, "0", "0", "0", "0")); }
            catch (CisloObsadeneException e) { throw e; }
        });
        Klient novy = b.prihlas("test.java@test.sk", "tajne").orElseThrow();

        Ucet u = b.ucet(novy, cislo);
        over("účet s prečerpaním načítaný: " + u.zostatok(), u.jeMinus() && u.zostatok().compareTo(d("100")) == 0
                && u.limitPrecerpania().compareTo(d("300")) == 0);
        ocakavajChybu("cudzí účet nie je prístupný", () -> b.ucet(eva, cislo));

        String t = Pokyny.novy();
        over("vklad 50,25", b.vklad(cislo, d("50.25"), t));
        over("ten istý pokyn sa nevykoná druhýkrát", !b.vklad(cislo, d("50.25"), t));
        over("zostatok 150,25", b.ucet(novy, cislo).zostatok().compareTo(d("150.25")) == 0);
        ocakavajChybu("záporná suma", () -> b.vklad(cislo, d("-1"), Pokyny.novy()));
        ocakavajChybu("vklad na neexistujúci účet", () -> b.vklad("NEEXISTUJE", d("1"), Pokyny.novy()));
        ocakavajChybu("zlý formát sumy", () -> BankaService.cislo("1,234"));
        ocakavajChybu("výber cudzím klientom", () -> b.vyber(eva, cislo, d("1"), Pokyny.novy()));
        ocakavajChybu("výber operátorom", () -> b.vyber(op, cislo, d("1"), Pokyny.novy()));
        over("výber 400 (do minusu v limite)", b.vyber(novy, cislo, d("400"), Pokyny.novy()));
        over("zostatok -249,75", b.ucet(novy, cislo).zostatok().compareTo(d("-249.75")) == 0);
        String zlyToken = Pokyny.novy();
        ocakavajChybu("výber nad limit", () -> b.vyber(novy, cislo, d("100"), zlyToken));
        over("neúspešný výber nespotreboval token (rollback)", b.vyber(novy, cislo, d("50.25"), zlyToken));
        over("zostatok -300,00 na hranici limitu", b.ucet(novy, cislo).zostatok().compareTo(d("-300")) == 0);

        over("úrok jednému účtu", b.urok(op, cislo, Pokyny.novy()));
        over("zostatok po úroku v mínuse 10 % = -330,00", b.ucet(novy, cislo).zostatok().compareTo(d("-330")) == 0);
        ocakavajChybu("úrok bez operátora", () -> b.urok(eva, null, Pokyny.novy()));

        var zoznam = b.klienti(op, null, "vek", false);
        over("zoznam klientov podľa veku (" + zoznam.size() + ")", zoznam.size() >= 4);
        over("filter operátorov", b.klienti(op, Rola.OPERATOR, "id", true).stream().allMatch(Klient::jeOperator));
        over("majiteľ vidí iba svoje účty", b.ucty(eva).stream().allMatch(x -> x.idMajitela() == eva.id()));

        ocakavajChybu("zrušenie so zlým potvrdením", () -> b.zrusUcet(op, cislo, "zle"));
        b.zrusUcet(op, cislo, cislo);
        ocakavajChybu("zrušený účet už neexistuje", () -> b.ucet(op, cislo));

        System.out.println(chyby == 0 ? "\nVŠETKO V PORIADKU" : "\nPOČET CHÝB: " + chyby);
        System.exit(chyby == 0 ? 0 : 1);
    }
}
