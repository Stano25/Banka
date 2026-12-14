package sk.mojabanka.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Úvodná obrazovka: prihlásenie a vklad bez prihlásenia (ako web "/" bez session). */
final class PrihlasenieView {
    private PrihlasenieView() { }

    static Node vytvor(Okno okno) {
        TextField email = Ui.textPole("");
        PasswordField heslo = new PasswordField();
        Button prihlas = Ui.tlacidlo("Prihlásiť sa", "button-primary");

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

        VBox login = Ui.panel(Ui.podnadpis("Prihlásenie do banky"),
                Ui.pole("E-mail", email), Ui.pole("Heslo", heslo), prihlas);
        VBox vklad = Ui.panel(Ui.podnadpis("Vklad bez prihlásenia"), PohybForm.vytvor(okno, null, false));
        HBox.setHgrow(login, Priority.ALWAYS);
        HBox.setHgrow(vklad, Priority.ALWAYS);
        login.setMaxWidth(Double.MAX_VALUE);
        vklad.setMaxWidth(Double.MAX_VALUE);
        HBox panely = new HBox(20, login, vklad);
        panely.setAlignment(Pos.TOP_CENTER);
        return new VBox(16, Ui.nadpis("Internet banking"), panely);
    }
}
