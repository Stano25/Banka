package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;

/** Detail klienta a jeho účtov je určený iba operátorovi. */
final class KlientView {
    private KlientView() { }

    static Node vytvor(Okno okno, int id) {
        Klient k = okno.banka().klient(okno.klient(), id);
        Button uprav = new Button("Upraviť klienta");
        uprav.setOnAction(e -> okno.upravKlienta(id));
        GridPane profil = Ui.formular();
        Ui.udaj(profil, "ID", String.valueOf(k.id()));
        Ui.udaj(profil, "Rola", k.rola().toString());
        Ui.udaj(profil, "E-mail", k.email());
        Ui.udaj(profil, "Dátum narodenia", Ui.datum(k.datumNarodenia()));
        Ui.udaj(profil, "Vek", k.vek() == null ? "—" : String.valueOf(k.vek()));
        Ui.udaj(profil, "Adresa", Ui.text(k.adresa()));
        Ui.udaj(profil, "Telefón", Ui.text(k.telefon()));
        VBox v = new VBox(10, Ui.hlavicka(k.celeMeno(), Ui.spat("zoznam klientov", okno::klienti), uprav),
                Ui.skupina("Údaje klienta", profil),
                Ui.skupina("Účty klienta", TabulkaUctov.vytvor(okno, okno.banka().uctyKlienta(okno.klient(), id))));
        if (id != okno.klient().id()) {
            TextField potvrdenie = new TextField();
            Button zmaz = new Button("Zmazať klienta");
            zmaz.setOnAction(e -> Ui.bezpecne(okno, () -> {
                if (!Ui.potvrd("Zmazať klienta " + k.celeMeno() + " aj všetky jeho účty?")) return;
                okno.banka().zmazKlienta(okno.klient(), id, potvrdenie.getText());
                okno.oznamPotom("Klient a jeho účty boli zmazané.", false);
                okno.klienti();
            }));
            TitledPane mazanie = new TitledPane("Zmazať klienta a jeho účty",
                    new VBox(8, new Label("Na potvrdenie zopakujte e-mail klienta"), potvrdenie, zmaz));
            mazanie.setExpanded(false);
            v.getChildren().add(mazanie);
        }
        return v;
    }
}
