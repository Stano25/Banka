package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.TypUctu;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.BankaService;
import sk.mojabanka.service.CisloObsadeneException;

/** Formulár na otvorenie účtu (iba operátor). Číslo účtu sa navrhne automaticky. */
public class NovyUcetController {
    @FXML private TitledPane panel;
    @FXML private Button spatBtn;
    @FXML private Button ulozBtn;
    private HlavneOknoController okno;

    @FXML private TextField cislo;
    @FXML private ComboBox<Klient> majitel;
    @FXML private ComboBox<TypUctu> typ;
    @FXML private Label zostatokPopis;
    @FXML private TextField zostatok;
    @FXML private TextField urok;
    @FXML private TextField limit;
    @FXML private TextField urokMinus;
    private Ucet povodny;

    void nastav(HlavneOknoController okno, Ucet povodny) {
        this.okno = okno;
        this.povodny = povodny;
        majitel.getItems().addAll(okno.banka().majitelia(okno.klient()));
        typ.getItems().addAll(TypUctu.values());

        if (povodny == null) {
            cislo.setText(okno.banka().dalsieCisloUctu());
            typ.setValue(TypUctu.BEZNY);
        } else {
            panel.setText("Úprava účtu");
            ulozBtn.setText("Uložiť zmeny");
            spatBtn.setText("Späť na detail účtu");
            cislo.setEditable(false);
            Ui.zobraz(zostatok, false);
            Ui.zobraz(zostatokPopis, false);
            cislo.setText(povodny.cisloUctu());
            typ.setValue(povodny.typ());
            urok.setText(povodny.urok().toPlainString());
            limit.setText(povodny.limitPrecerpania().toPlainString());
            urokMinus.setText(povodny.urokVMinuse().toPlainString());

            // Staršie účty môžu mať za vlastníka aj operátora.
            Klient vlastnik = okno.banka().klient(okno.klient(), povodny.idMajitela());
            if (vlastnik.jeOperator()) {
                majitel.getItems().add(vlastnik);
            }
            majitel.setValue(vlastnik);
        }
        limit.disableProperty().bind(typ.valueProperty().isNotEqualTo(TypUctu.MINUS));
        urokMinus.disableProperty().bind(limit.disableProperty());
    }

    @FXML
    private void spat() {
        if (povodny == null) {
            okno.domov();
        } else {
            okno.detailUctu(povodny.cisloUctu());
        }
    }

    @FXML
    private void uloz() {
        Klient m = majitel.getValue();
        if (m == null) {
            okno.oznam("Vyberte majiteľa účtu.", true);
            return;
        }
        try {
            var udaje = new BankaService.NovyUcet(cislo.getText(), m.id(), typ.getValue(),
                    zostatok.getText(), urok.getText(), limit.getText(), urokMinus.getText());
            if (povodny == null) {
                okno.banka().otvorUcet(okno.klient(), udaje);
                okno.oznamPotom("Účet bol otvorený.", false);
            } else {
                okno.banka().upravUcet(okno.klient(), povodny.cisloUctu(), udaje);
                okno.oznamPotom("Zmeny účtu boli uložené.", false);
            }
            okno.detailUctu(cislo.getText().strip());
        } catch (CisloObsadeneException ex) {
            cislo.setText(okno.banka().dalsieCisloUctu());
            okno.oznam(ex.getMessage(), true);
        } catch (RuntimeException ex) {
            okno.oznam(ex.getMessage(), true);
        }
    }
}
