package sk.mojabanka;

import sk.mojabanka.db.Databaza;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;
import sk.mojabanka.model.TypUctu;
import sk.mojabanka.model.UcetDoMinusu;
import sk.mojabanka.service.BankaException;
import sk.mojabanka.service.BankaService;
import sk.mojabanka.service.BankaService.NovyUcet;
import sk.mojabanka.service.BankaService.UdajeKlienta;

import java.nio.file.Files;
import java.nio.file.Path;

import static sk.mojabanka.service.BankaService.cislo;
import static sk.mojabanka.service.Pokyny.novy;

public class Konzola {
    private static void over(boolean vysledok, String popis) {
        if (!vysledok) {
            throw new AssertionError(popis);
        }
        System.out.println("[OK] " + popis);
    }

    private static void zamietni(String popis, Runnable pokus) {
        try {
            pokus.run();
        } catch (BankaException e) {
            System.out.println("[OK] " + popis + " – " + e.getMessage());
            return;
        }
        throw new AssertionError(popis);
    }

    public static void main(String[] args) throws Exception {
        Path subor = Files.createTempFile("banka-skuska-", ".db");
        try {
            skuska(new BankaService(new Databaza(subor)));
        } finally {
            Files.deleteIfExists(subor);
        }
    }

    private static void skuska(BankaService banka) {
        String email = "test@test.sk";
        String ucetTestu = "SK55555555555555";
        over(banka.prihlas("operator@banka.sk", "zle").isEmpty(), "Chybné heslo");
        Klient op = banka.prihlas("operator@banka.sk", "admin123").orElseThrow();
        over(op.jeOperator(), "Prihlásenie operátora");
        var osoba = new UdajeKlienta("Tomáš", "Test", email, "", "", "");
        int id = banka.pridajKlienta(op, osoba, Rola.MAJITEL, "test123");
        Klient k = banka.prihlas(email, "test123").orElseThrow();
        over(k.id() == id, "Nový klient " + k);
        zamietni("Rovnaký e-mail", () -> banka.pridajKlienta(op, osoba, Rola.MAJITEL, "ine"));
        banka.upravKlienta(op, id, new UdajeKlienta("Tomáš", "Test", email, "", "Hlavná 1", ""));
        over("Hlavná 1".equals(banka.klient(op, id).adresa()), "Úprava adresy");
        var ucet = new NovyUcet(ucetTestu, id, TypUctu.MINUS, "100", "2", "50", "10");
        zamietni("Otvorenie majiteľom", () -> banka.otvorUcet(k, ucet));
        banka.otvorUcet(op, ucet);
        zamietni("Obsadené číslo", () -> banka.otvorUcet(op, ucet));
        over(banka.ucet(k, ucetTestu) instanceof UcetDoMinusu, "Otvorenie a načítanie účtu");
        zamietni("Cudzí účet", () -> banka.ucet(k, "SK30000000000003"));
        zamietni("Výber z cudzieho účtu", () -> banka.vyber(k, "SK30000000000003", cislo("1"), novy()));
        zamietni("Výber operátorom", () -> banka.vyber(op, ucetTestu, cislo("1"), novy()));
        zamietni("Záporný vklad", () -> banka.vklad(ucetTestu, cislo("-1"), novy()));
        String token = novy();
        banka.vklad(ucetTestu, cislo("10"), token);
        over(!banka.vklad(ucetTestu, cislo("10"), token), "Opakovaný vklad sa nezapočítal");
        over(banka.ucet(k, ucetTestu).zostatok().compareTo(cislo("110")) == 0, "Vklad bez prihlásenia");
        banka.vyber(k, ucetTestu, cislo("160"), novy());
        over(banka.ucet(k, ucetTestu).zostatok().compareTo(cislo("-50")) == 0, "Výber presne do limitu");
        zamietni("Cent nad limit", () -> banka.vyber(k, ucetTestu, cislo("0,01"), novy()));
        zamietni("Úročenie majiteľom", () -> banka.urok(k, ucetTestu, novy()));
        banka.urok(op, ucetTestu, novy());
        over(banka.ucet(k, ucetTestu).zostatok().compareTo(cislo("-55")) == 0, "Úrok v mínuse 10 %");
        banka.vklad(ucetTestu, cislo("155"), novy());
        banka.urok(op, ucetTestu, novy());
        over(banka.ucet(k, ucetTestu).zostatok().compareTo(cislo("102")) == 0, "Úrok 2 % po splatení dlhu");
        banka.upravUcet(op, ucetTestu, new NovyUcet(ucetTestu, id, TypUctu.BEZNY, "", "1", "", ""));
        over(!banka.ucet(k, ucetTestu).jeMinus(), "Zmena na bežný účet");
        zamietni("Bežný účet pod nulu", () -> banka.vyber(k, ucetTestu, cislo("102,01"), novy()));
        zamietni("Nesprávne číslo", () -> banka.zrusUcet(op, ucetTestu, "zle"));
        banka.zrusUcet(op, ucetTestu, ucetTestu);
        over(banka.ucty(k).isEmpty(), "Zrušenie účtu");
        zamietni("Nesprávny e-mail", () -> banka.zmazKlienta(op, id, "zle"));
        banka.zmazKlienta(op, id, email);
        over(banka.prihlas(email, "test123").isEmpty(), "Zmazanie klienta");
    }
}
