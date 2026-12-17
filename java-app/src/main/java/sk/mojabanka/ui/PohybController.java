package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.BankaService;
import sk.mojabanka.service.Pokyny;

import java.math.BigDecimal;

public class PohybController {
    @FXML private Label popisUctu;
    @FXML private TextField ucetPole;
    @FXML private TextField sumaPole;
    @FXML private Button vyberBtn;

    private HlavneOknoController okno;
    private Ucet ucet;
    private final String pokyn = Pokyny.novy();

    // Pri vklade bez otvoreného detailu zadáva číslo účtu používateľ.
    void nastav(HlavneOknoController okno, Ucet ucet) {
        this.okno = okno;
        this.ucet = ucet;
        Ui.zobraz(popisUctu, ucet == null);
        Ui.zobraz(ucetPole, ucet == null);
        Ui.zobraz(vyberBtn, ucet != null && !okno.klient().jeOperator());
    }

    @FXML
    private void vloz() {
        Ui.bezpecne(okno, () -> {
            String cislo = ucetPole.getText().strip();
            if (ucet != null) {
                cislo = ucet.cisloUctu();
            }
            BigDecimal suma = BankaService.cislo(sumaPole.getText());
            boolean ok = okno.banka().vklad(cislo, suma, pokyn);
            Ui.vysledokPokynu(okno, ok, "Vklad bol zaúčtovaný.");
            if (ucet == null) {
                okno.domov();
            } else {
                okno.detailUctu(cislo);
            }
        });
    }

    @FXML
    private void vyber() {
        Ui.bezpecne(okno, () -> {
            BigDecimal suma = BankaService.cislo(sumaPole.getText());
            boolean ok = okno.banka().vyber(okno.klient(), ucet.cisloUctu(), suma, pokyn);
            Ui.vysledokPokynu(okno, ok, "Výber bol zaúčtovaný.");
            okno.detailUctu(ucet.cisloUctu());
        });
    }
}
