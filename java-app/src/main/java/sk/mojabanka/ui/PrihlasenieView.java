package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;

/** Úvodná obrazovka: prihlásenie a vklad bez prihlásenia (ako web "/" bez session). */
final class PrihlasenieView {
    private PrihlasenieView() { }

    static Node vytvor(Okno okno) {
        TextField email = new TextField();
        PasswordField heslo = new PasswordField();
        Button prihlas = new Button("Prihlásiť sa");

        Runnable akcia = () -> {
            String e = email.getText(), h = heslo.getText();
            if (e.isBlank() || h.isEmpty()) { okno.oznam("Zadajte e-mail aj heslo.", true); return; }
            Ui.naPozadi(prihlas, () -> okno.banka().prihlas(e, h), v -> {
                if (v.isPresent()) okno.prihlaseny(v.get());
                else okno.oznam("E-mail alebo heslo je nesprávne.", true);
            }, ex -> okno.oznam(ex.getMessage(), true));
        };
        prihlas.setOnAction(ev -> akcia.run());
        heslo.setOnAction(ev -> akcia.run());
        email.setOnAction(ev -> heslo.requestFocus());

        GridPane login = Ui.formular();
        Ui.pole(login, "E-mail", email);
        Ui.pole(login, "Heslo", heslo);
        login.add(prihlas, 1, 2);
        GridPane panely = Ui.formular();
        ColumnConstraints stlpec = new ColumnConstraints();
        stlpec.setPercentWidth(50);
        panely.getColumnConstraints().addAll(stlpec, stlpec);
        panely.addRow(0, Ui.skupina("Prihlásenie do banky", login),
                Ui.skupina("Vklad bez prihlásenia", PohybForm.vytvor(okno, null, false)));
        return panely;
    }
}
