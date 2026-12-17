package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Klient;

public class KlientController {
    @FXML private Label nadpis;
    @FXML private Label id;
    @FXML private Label rola;
    @FXML private Label email;
    @FXML private Label datum;
    @FXML private Label vek;
    @FXML private Label adresa;
    @FXML private Label telefon;
    @FXML private TitledPane mazanie;
    @FXML private TextField potvrdenie;
    @FXML private TabulkaUctovController tabulkaController;

    private HlavneOknoController okno;
    private Klient klient;

    void nastav(HlavneOknoController okno, Klient klient) {
        this.okno = okno;
        this.klient = klient;
        nadpis.setText(klient.celeMeno());
        id.setText(String.valueOf(klient.id()));
        rola.setText(klient.rola().toString());
        email.setText(klient.email());
        datum.setText(Ui.datum(klient.datumNarodenia()));
        vek.setText(Ui.vek(klient.vek()));
        adresa.setText(Ui.text(klient.adresa()));
        telefon.setText(Ui.text(klient.telefon()));
        tabulkaController.nastav(okno, okno.banka().uctyKlienta(okno.klient(), klient.id()));
        Ui.zobraz(mazanie, klient.id() != okno.klient().id());
    }

    @FXML
    private void spat() {
        okno.klienti();
    }

    @FXML
    private void uprav() {
        okno.upravKlienta(klient.id());
    }

    @FXML
    private void zmaz() {
        if (!Ui.potvrd("Zmazať klienta " + klient.celeMeno() + " aj všetky jeho účty?")) {
            return;
        }
        Ui.bezpecne(okno, () -> {
            okno.banka().zmazKlienta(okno.klient(), klient.id(), potvrdenie.getText());
            okno.oznamPotom("Klient a jeho účty boli zmazané.", false);
            okno.klienti();
        });
    }
}
