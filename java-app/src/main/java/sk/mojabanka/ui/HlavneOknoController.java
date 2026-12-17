package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;
import sk.mojabanka.service.BankaException;
import sk.mojabanka.service.BankaService;

import java.io.IOException;
import java.util.function.Consumer;

public class HlavneOknoController {
    @FXML private ToolBar hlavicka;
    @FXML private Button klientiBtn;
    @FXML private Label meno;
    @FXML private Label sprava;
    @FXML private ScrollPane scroll;
    @FXML private VBox obsah;

    private BankaService banka;
    private Klient klient;
    private boolean ponechatOznam;

    void spusti(BankaService banka) {
        this.banka = banka;
        odhlas();
    }

    BankaService banka() {
        return banka;
    }

    Klient klient() {
        return klient;
    }

    void prihlaseny(Klient klient) {
        this.klient = klient;
        Ui.zobraz(hlavicka, true);
        Ui.zobraz(klientiBtn, klient.jeOperator());
        domov();
    }

    @FXML
    void odhlas() {
        klient = null;
        meno.setText("");
        Ui.zobraz(hlavicka, false);
        ponechatOznam = false;
        domov();
    }

    // Najskôr pripravíme novú obrazovku, až potom vymeníme obsah okna.
    private <T> void ukaz(String subor, Consumer<T> nastav) {
        try {
            if (klient != null) {
                klient = banka.prihlasenyKlient(klient);
                meno.setText(klient.celeMeno());
            }
            FXMLLoader loader = new FXMLLoader(getClass().getResource(subor));
            Parent stranka = loader.load();
            nastav.accept(loader.getController());
            obsah.getChildren().setAll(stranka);
            if (!ponechatOznam) {
                Ui.zobraz(sprava, false);
            }
            ponechatOznam = false;
            scroll.setVvalue(0);
        } catch (BankaException e) {
            // Klient alebo účet mohol byť medzitým zmazaný cez web.
            if (subor.equals("ucty.fxml")) {
                odhlas();
            } else {
                domov();
            }
            oznam(e.getMessage(), true);
        } catch (IOException e) {
            throw new IllegalStateException("Nepodarilo sa načítať " + subor, e);
        }
    }

    @FXML
    void domov() {
        if (klient == null) {
            ukaz("prihlasenie.fxml", (PrihlasenieController c) -> c.nastav(this));
        } else {
            ukaz("ucty.fxml", (UctyController c) -> c.nastav(this));
        }
    }

    @FXML
    void klienti() {
        ukaz("klienti.fxml", (KlientiController c) -> c.nastav(this));
    }

    void detailKlienta(int id) {
        ukaz("klient.fxml", (KlientController c) -> c.nastav(this, banka.klient(klient, id)));
    }

    void detailUctu(String cislo) {
        ukaz("ucet.fxml", (UcetController c) -> c.nastav(this, banka.ucet(klient, cislo)));
    }

    void novyKlient() {
        ukaz("novy-klient.fxml", (NovyKlientController c) -> c.nastav(this, null));
    }

    void upravKlienta(int id) {
        ukaz("novy-klient.fxml", (NovyKlientController c) -> c.nastav(this, banka.klient(klient, id)));
    }

    void novyUcet() {
        ukaz("novy-ucet.fxml", (NovyUcetController c) -> c.nastav(this, null));
    }

    void upravUcet(String cislo) {
        ukaz("novy-ucet.fxml", (NovyUcetController c) -> c.nastav(this, banka.ucet(klient, cislo)));
    }

    void oznam(String text, boolean chyba) {
        if (chyba) {
            text = "Chyba: " + text;
        }
        sprava.setText(text);
        Ui.zobraz(sprava, true);
        ponechatOznam = false;
        scroll.setVvalue(0);
    }

    void oznamPotom(String text, boolean chyba) {
        oznam(text, chyba);
        ponechatOznam = true;
    }
}
