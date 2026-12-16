package sk.mojabanka.ui;

import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.GridPane;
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
    static GridPane vytvor(Okno okno, String pevnyUcet, boolean vyber) {
        TextField ucetPole = new TextField();
        TextField sumaPole = new TextField();
        sumaPole.setPromptText("0,00");
        Button vklad = new Button("Vložiť peniaze");
        Button vyberBtn = new Button("Vybrať peniaze");
        String pokyn = Pokyny.novy();   // jeden token na jedno odoslanie formulára

        Runnable po = () -> {
            if (pevnyUcet != null) okno.detailUctu(pevnyUcet); else okno.domov();
        };

        vklad.setOnAction(e -> {
            Ui.bezpecne(okno, () -> {
                String ucet = pevnyUcet != null ? pevnyUcet : ucetPole.getText().strip();
                BigDecimal suma = BankaService.cislo(sumaPole.getText());
                boolean vykonane = okno.banka().vklad(ucet, suma, pokyn);
                okno.oznamPotom(vykonane ? "Vklad bol zaúčtovaný." : "Tento pokyn už bol spracovaný.", false);
                po.run();
            });
        });
        vyberBtn.setOnAction(e -> {
            Ui.bezpecne(okno, () -> {
                BigDecimal suma = BankaService.cislo(sumaPole.getText());
                boolean vykonane = okno.banka().vyber(okno.klient(), pevnyUcet, suma, pokyn);
                okno.oznamPotom(vykonane ? "Výber bol zaúčtovaný." : "Tento pokyn už bol spracovaný.", false);
                po.run();
            });
        });

        GridPane f = Ui.formular();
        if (pevnyUcet == null) Ui.pole(f, "Číslo účtu", ucetPole);
        Ui.pole(f, "Suma v EUR", sumaPole);
        HBox akcie = new HBox(8, vklad);
        if (vyber && pevnyUcet != null) akcie.getChildren().add(vyberBtn);
        f.add(akcie, 1, f.getRowCount());
        return f;
    }
}
