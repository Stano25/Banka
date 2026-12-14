package sk.mojabanka.console;

import sk.mojabanka.db.Databaza;
import sk.mojabanka.model.*;
import sk.mojabanka.service.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Files;

/** Opakovateľný test nad novou dočasnou databázou. Nikdy neotvára pracovnú bank.db. */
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

    public static void main(String[] args) throws Exception {
        Path subor = Files.createTempFile("banka-test-", ".db");
        try {
            spusti(new BankaService(new Databaza(subor)));
        } finally {
            Files.deleteIfExists(subor);
        }
        if (chyby != 0) throw new AssertionError("Počet chýb: " + chyby);
        System.out.println("VŠETKO V PORIADKU");
    }

    private static void spusti(BankaService b) {
        Klient op = b.prihlas("OPERATOR@banka.sk", "admin123").orElse(null);
        over("prihlásenie operátora (hash z Pythonu, e-mail bez ohľadu na veľkosť písmen)", op != null && op.jeOperator());
        over("nesprávne heslo", b.prihlas("operator@banka.sk", "zle").isEmpty());
        Klient eva = b.prihlas("eva.mala@test.sk", "heslo2").orElseThrow();
        Klient jan = b.prihlas("jan.novak@test.sk", "heslo1").orElseThrow();

        var udaje = new BankaService.UdajeKlienta("Test", "Java", "Test.Java@test.sk",
                "2000-01-31", "Ulica 1", "+421 900 000 000");
        int id = b.pridajKlienta(op, udaje, Rola.MAJITEL, "tajne");
        over("klient pridaný, ID " + id, id > 0);
        ocakavajChybu("duplicitný e-mail", () -> b.pridajKlienta(op, udaje, Rola.MAJITEL, "x"));
        ocakavajChybu("budúci dátum narodenia", () -> b.pridajKlienta(op, new BankaService.UdajeKlienta(
                "A", "B", "iny@test.sk", "2999-01-01", "", ""), Rola.MAJITEL, "x"));
        ocakavajChybu("klient nie je operátor", () -> b.pridajKlienta(eva, udaje, Rola.MAJITEL, "x"));
        ocakavajChybu("majiteľ nesmie čítať profil klienta", () -> b.klient(eva, id));
        ocakavajChybu("zákaz zmazania seba", () -> b.zmazKlienta(op, op.id(), op.email()));

        String cislo = b.dalsieCisloUctu();
        System.out.println("       navrhnuté číslo účtu: " + cislo);
        b.otvorUcet(op, new BankaService.NovyUcet(cislo, id, TypUctu.MINUS, "100", "1,5", "300", "10"));
        ocakavajChybu("obsadené číslo účtu", () -> b.otvorUcet(op,
                new BankaService.NovyUcet(cislo, id, TypUctu.BEZNY, "0", "0", "0", "0")));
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

        var zmena = new BankaService.UdajeKlienta("Zmena", "Profil", "novy@test.sk", "", "Prešov", "");
        ocakavajChybu("neoprávnená úprava klienta", () -> b.upravKlienta(eva, id, zmena));
        b.upravKlienta(op, id, zmena);
        over("zmena profilu zachovala heslo a rolu", b.prihlas("novy@test.sk", "tajne")
                .filter(k -> k.rola() == Rola.MAJITEL && k.datumNarodenia() == null && "Prešov".equals(k.adresa()))
                .isPresent());
        ocakavajChybu("účet v mínuse nesmie byť bežný", () -> b.upravUcet(op, cislo,
                new BankaService.NovyUcet(cislo, id, TypUctu.BEZNY, "0", "1", "", "")));
        ocakavajChybu("zníženie limitu pod dlh", () -> b.upravUcet(op, cislo,
                new BankaService.NovyUcet(cislo, id, TypUctu.MINUS, "0", "1", "200", "0")));
        var zmenaUctu = new BankaService.NovyUcet(cislo, jan.id(), TypUctu.MINUS, "0", "2", "300", "9");
        ocakavajChybu("majiteľ nesmie upraviť účet", () -> b.upravUcet(novy, cislo, zmenaUctu));
        b.upravUcet(op, cislo, zmenaUctu);
        over("zmena majiteľa nemení zostatok", b.ucet(jan, cislo).zostatok().compareTo(d("-330")) == 0);
        ocakavajChybu("pôvodný majiteľ stratil prístup", () -> b.ucet(novy, cislo));
        ocakavajChybu("zrušenie so zlým potvrdením", () -> b.zrusUcet(op, cislo, "zle"));
        b.zrusUcet(op, cislo, cislo);
        ocakavajChybu("opakovanie zrušenia", () -> b.zrusUcet(op, cislo, cislo));
        b.otvorUcet(op, new BankaService.NovyUcet(cislo, id, TypUctu.BEZNY, "1", "0,50", "", ""));
        String token = Pokyny.novy();
        b.urok(op, null, token);
        over("hromadný úrok a zaokrúhlenie polovice centa", b.ucet(op, cislo).zostatok().compareTo(d("1.01")) == 0);
        over("opakovaný hromadný úrok", !b.urok(op, null, token));
        ocakavajChybu("chybné potvrdenie zmazania klienta", () -> b.zmazKlienta(op, id, "zle"));
        b.zmazKlienta(op, id, zmena.email());
        ocakavajChybu("zmazaný klient", () -> b.klient(op, id));
        ocakavajChybu("zmazanie aj s účtom", () -> b.ucet(op, cislo));
        ocakavajChybu("neplatné prihlásenie", () -> b.ucty(novy));
    }
}
