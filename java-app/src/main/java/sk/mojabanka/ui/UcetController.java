package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.Pokyny;

public class UcetController {
    @FXML private Label nadpis;
    @FXML private Label cislo;
    @FXML private Label majitel;
    @FXML private Label zostatok;
    @FXML private Label urok;
    @FXML private Label limit;
    @FXML private Label limitPopis;
    @FXML private Label urokMinus;
    @FXML private Label urokMinusPopis;
    @FXML private TitledPane operacie;
    @FXML private TitledPane urocenie;
    @FXML private TitledPane rusenie;
    @FXML private TextField potvrdenie;
    @FXML private Button upravBtn;
    @FXML private PohybController pohybController;

    private HlavneOknoController okno;
    private String cisloUctu;
    private final String pokyn = Pokyny.novy();

    void nastav(HlavneOknoController okno, Ucet ucet) {
        this.okno = okno;
        cisloUctu = ucet.cisloUctu();
        nadpis.setText(ucet.typ().toString());
        cislo.setText(cisloUctu);
        majitel.setText(ucet.menoMajitela());
        zostatok.setText(Ui.suma(ucet.zostatok()) + " €");
        urok.setText(Ui.suma(ucet.urok()) + " %");
        if (ucet.jeMinus()) {
            limit.setText(Ui.suma(ucet.limitPrecerpania()) + " €");
            urokMinus.setText(Ui.suma(ucet.urokVMinuse()) + " %");
        } else {
            Ui.zobraz(limit, false);
            Ui.zobraz(limitPopis, false);
            Ui.zobraz(urokMinus, false);
            Ui.zobraz(urokMinusPopis, false);
        }

        boolean operator = okno.klient().jeOperator();
        Ui.zobraz(upravBtn, operator);
        Ui.zobraz(urocenie, operator);
        Ui.zobraz(rusenie, operator);
        if (operator) {
            operacie.setText("Vklad na účet");
        }
        pohybController.nastav(okno, ucet);
    }

    @FXML
    private void spat() {
        okno.domov();
    }

    @FXML
    private void uprav() {
        okno.upravUcet(cisloUctu);
    }

    @FXML
    private void pripisUrok() {
        Ui.bezpecne(okno, () -> {
            boolean ok = okno.banka().urok(okno.klient(), cisloUctu, pokyn);
            Ui.vysledokPokynu(okno, ok, "Úrok bol pripísaný.");
            okno.detailUctu(cisloUctu);
        });
    }

    @FXML
    private void zrus() {
        if (!Ui.potvrd("Naozaj zrušiť účet " + cisloUctu + "? Túto akciu nemožno vrátiť.")) {
            return;
        }
        Ui.bezpecne(okno, () -> {
            okno.banka().zrusUcet(okno.klient(), cisloUctu, potvrdenie.getText());
            okno.oznamPotom("Účet bol zrušený.", false);
            okno.domov();
        });
    }
}
