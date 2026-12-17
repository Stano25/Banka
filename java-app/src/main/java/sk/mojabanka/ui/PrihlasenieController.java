package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;

public class PrihlasenieController {
    @FXML private TextField email;
    @FXML private PasswordField heslo;
    @FXML private Button prihlasBtn;
    @FXML private PohybController pohybController;
    private HlavneOknoController okno;

    void nastav(HlavneOknoController okno) {
        this.okno = okno;
        pohybController.nastav(okno, null);
    }

    @FXML
    private void prejdiNaHeslo() {
        heslo.requestFocus();
    }

    @FXML
    private void prihlas() {
        String adresa = email.getText();
        String zadaneHeslo = heslo.getText();
        if (adresa.isBlank() || zadaneHeslo.isEmpty()) {
            okno.oznam("Zadajte e-mail aj heslo.", true);
            return;
        }
        Ui.naPozadi(prihlasBtn, () -> okno.banka().prihlas(adresa, zadaneHeslo), klient -> {
            if (klient.isPresent()) {
                okno.prihlaseny(klient.get());
            } else {
                okno.oznam("E-mail alebo heslo je nesprávne.", true);
            }
        }, chyba -> okno.oznam(chyba.getMessage(), true));
    }
}
