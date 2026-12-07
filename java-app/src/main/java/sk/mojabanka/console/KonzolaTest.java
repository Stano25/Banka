package sk.mojabanka.console;

import sk.mojabanka.db.DatabaseManager;
import sk.mojabanka.model.*;

public class KonzolaTest {
    public static void main(String[] args) {
        System.out.println("=== KONZOLOVY TEST MODELU MOJA BANKA ===");
        DatabaseManager.inicializujDatabazu();

        // 1. Test prihlasenia (korektny vs chybny vstup)
        System.out.println("\n--- 1. Test prihlasenia ---");
        Klient neuspesny = DatabaseManager.prihlasKlienta("operator@banka.sk", "zleheslo");
        System.out.println("Chybne prihlasenie (ocakavane null): " + neuspesny);

        Klient operator = DatabaseManager.prihlasKlienta("operator@banka.sk", "admin123");
        System.out.println("Korektne prihlasenie operatora: " + operator);

        // 2. Test pridania klientov
        System.out.println("\n--- 2. Test pridania klientov ---");
        Klient k1 = DatabaseManager.najdiKlientaPodlaEmailu("jan.novak@test.sk");
        if (k1 == null) {
            k1 = DatabaseManager.pridajKlienta(new Klient("Jan", "Novak", "jan.novak@test.sk", "heslo1", Rola.MAJITEL));
        }
        Klient k2 = DatabaseManager.najdiKlientaPodlaEmailu("eva.mala@test.sk");
        if (k2 == null) {
            k2 = DatabaseManager.pridajKlienta(new Klient("Eva", "Mala", "eva.mala@test.sk", "heslo2", Rola.MAJITEL));
        }
        System.out.println("Vytvoreni klienti: " + k1 + " | " + k2);

        // 3. Test vytvorenia uctov (opravneny operator vs neopravneny klient)
        System.out.println("\n--- 3. Test vytvorenia uctov ---");
        try {
            Ucet nepovoleny = new Ucet("SK99000000000099", k1.getId(), 100, 1.0);
            Ucet.vytvorUcet(nepovoleny, k1); // k1 nie je operator -> chyba!
        } catch (SecurityException e) {
            System.out.println("OK - Zachytena chyba neopravneneho vytvorenia uctu: " + e.getMessage());
        }

        if (DatabaseManager.najdiUcet("SK10000000000001") == null) {
            Ucet u1 = new Ucet("SK10000000000001", k1.getId(), 500.0, 2.0);
            Ucet.vytvorUcet(u1, operator);
        }
        if (DatabaseManager.najdiUcet("SK20000000000002") == null) {
            UcetDoMinusu u2 = new UcetDoMinusu("SK20000000000002", k1.getId(), 100.0, 1.5, 300.0, 10.0);
            Ucet.vytvorUcet(u2, operator);
        }

        Ucet bezny = DatabaseManager.najdiUcet("SK10000000000001");
        Ucet minusovy = DatabaseManager.najdiUcet("SK20000000000002");

        // 4. Test vkladu (hocikto - aj bez prihlasenia)
        System.out.println("\n--- 4. Test vkladu ---");
        bezny.vklad(150.0);
        System.out.println("Po vklade 150 EUR: " + bezny.zistiInformacie(k1));
        try {
            bezny.vklad(-50.0);
        } catch (IllegalArgumentException e) {
            System.out.println("OK - Zachyteny zaporny vklad: " + e.getMessage());
        }

        // 5. Test vyberu (iba majitel + limity precerpania)
        System.out.println("\n--- 5. Test vyberu ---");
        try {
            bezny.vyber(50.0, k2); // cudzi klient -> chyba!
        } catch (SecurityException e) {
            System.out.println("OK - Zachyteny vyber cudzim klientom: " + e.getMessage());
        }

        try {
            bezny.vyber(5000.0, k1); // viac nez ma na beznom ucte -> chyba!
        } catch (IllegalStateException e) {
            System.out.println("OK - Zachyteny vyber nad zostatok bezneho uctu: " + e.getMessage());
        }

        minusovy.vyber(250.0, k1); // zostatok 100 - 250 = -150 (limit je 300) -> OK
        System.out.println("Po vybere 250 EUR z uctu do minusu: " + minusovy.zistiInformacie(k1));

        // 6. Test zaratanie uroku (kladny aj zaporny zostatok)
        System.out.println("\n--- 6. Test zapocitania uroku ---");
        bezny.zapocitajUrok();
        minusovy.zapocitajUrok();
        System.out.println("Bezny ucet po uroku (+2%): " + bezny.zistiInformacie(operator));
        System.out.println("Ucet do minusu po uroku (-10%): " + minusovy.zistiInformacie(operator));

        // 7. Test prezerania udajov cudzim klientom
        System.out.println("\n--- 7. Test opravnenia prezerania ---");
        try {
            bezny.zistiInformacie(k2);
        } catch (SecurityException e) {
            System.out.println("OK - Zachyteny neopravneny pohlad na ucet: " + e.getMessage());
        }

        // 8. Test zmazania docasneho uctu a docasneho klienta
        System.out.println("\n--- 8. Test zmazania docasneho klienta a uctu ---");
        Klient docasny = DatabaseManager.pridajKlienta(new Klient("Temp", "User", "temp@test.sk", "123", Rola.MAJITEL));
        Ucet docasnyUcet = new Ucet("SK99999999999999", docasny.getId(), 10.0, 1.0);
        Ucet.vytvorUcet(docasnyUcet, operator);
        Ucet.zrusUcet("SK99999999999999", operator);
        DatabaseManager.zmazKlienta(docasny.getId());
        System.out.println("Docasny ucet a klient uspesne odstraneni z databazy.");
    }
}
