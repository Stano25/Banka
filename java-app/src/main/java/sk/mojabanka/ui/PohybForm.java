package sk.mojabanka.ui;

import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import sk.mojabanka.service.BankaService;
import sk.mojabanka.service.Pokyny;

import java.math.BigDecimal;

/** Formulár na vklad (a pre majiteľa aj výber). Bez pevného účtu si pýta číslo účtu. */
final class PohybForm {
    private PohybForm() { }

    /**
     * @param pevnyUcet číslo účtu v detaile, alebo null (vklad bez prihlásenia - pýta si číslo účtu)
     * @param vyber     zobraziť tlačidlo Vybrať peniaze
     */
    static VBox vytvor(Okno okno, String pevnyUcet, boolean vyber) {
        TextField ucetPole = Ui.textPole("");
        TextField sumaPole = Ui.textPole("");
        sumaPole.setPromptText("0,00");
        Button vklad = Ui.tlacidlo("Vložiť peniaze", "button-primary");
        Button vyberBtn = Ui.tlacidlo("Vybrať peniaze", "button-secondary");
        String[] pokyn = { Pokyny.novy() };   // jeden token na jedno odoslanie formulára

        Runnable po = () -> {
            pokyn[0] = Pokyny.novy();
            if (pevnyUcet != null) okno.detailUctu(pevnyUcet); else okno.domov();
        };

        vklad.setOnAction(e -> {
            Ui.bezpecne(okno, () -> {
                String ucet = pevnyUcet != null ? pevnyUcet : ucetPole.getText().strip();
                BigDecimal suma = BankaService.cislo(sumaPole.getText());
                boolean vykonane = okno.banka().vklad(ucet, suma, pokyn[0]);
                okno.oznamPotom(vykonane ? "Vklad bol zaúčtovaný." : "Tento pokyn už bol spracovaný.", false);
                po.run();
            });
        });
        vyberBtn.setOnAction(e -> {
            Ui.bezpecne(okno, () -> {
                BigDecimal suma = BankaService.cislo(sumaPole.getText());
                boolean vykonane = okno.banka().vyber(okno.klient(), pevnyUcet, suma, pokyn[0]);
                okno.oznamPotom(vykonane ? "Výber bol zaúčtovaný." : "Tento pokyn už bol spracovaný.", false);
                po.run();
            });
        });

        VBox f = new VBox(12);
        if (pevnyUcet == null) f.getChildren().add(Ui.pole("Číslo účtu", ucetPole));
        f.getChildren().add(Ui.pole("Suma v EUR", sumaPole));
        HBox akcie = new HBox(10, vklad);
        if (vyber && pevnyUcet != null) akcie.getChildren().add(vyberBtn);
        f.getChildren().add(akcie);
        return f;
    }
}
