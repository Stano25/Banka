package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.Pokyny;

import java.util.List;

public class UctyController {
    @FXML private Label nadpis;
    @FXML private Button otvorBtn;
    @FXML private TitledPane vklad;
    @FXML private TitledPane urocenie;
    @FXML private TabulkaUctovController tabulkaController;
    @FXML private PohybController pohybController;

    private HlavneOknoController okno;
    private final String pokyn = Pokyny.novy();

    void nastav(HlavneOknoController okno) {
        this.okno = okno;
        List<Ucet> ucty = okno.banka().ucty(okno.klient());
        tabulkaController.nastav(okno, ucty);
        boolean operator = okno.klient().jeOperator();
        Ui.zobraz(otvorBtn, operator);
        Ui.zobraz(vklad, !operator);
        Ui.zobraz(urocenie, operator && !ucty.isEmpty());
        if (!operator) {
            nadpis.setText("Moje účty");
            pohybController.nastav(okno, null);
        }
    }

    @FXML
    private void obnov() {
        okno.domov();
    }

    @FXML
    private void otvor() {
        okno.novyUcet();
    }

    @FXML
    private void pripisUroky() {
        if (!Ui.potvrd("Naozaj pripísať úrok všetkým účtom v banke?")) {
            return;
        }
        Ui.bezpecne(okno, () -> {
            boolean ok = okno.banka().urok(okno.klient(), null, pokyn);
            Ui.vysledokPokynu(okno, ok, "Úrok bol pripísaný.");
            okno.domov();
        });
    }
}
