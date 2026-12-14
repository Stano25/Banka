package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;

/** Detail klienta a jeho účtov je určený iba operátorovi. */
final class KlientView {
    private KlientView() { }

    static Node vytvor(Okno okno, int id) {
        Klient k = okno.banka().klient(okno.klient(), id);
        Button uprav = Ui.tlacidlo("Upraviť klienta", "button-primary");
        uprav.setOnAction(e -> okno.upravKlienta(id));
        VBox profil = Ui.panel(
                Ui.riadokUdaja("ID", String.valueOf(k.id())),
                Ui.riadokUdaja("Rola", k.rola().toString()),
                Ui.riadokUdaja("E-mail", k.email()),
                Ui.riadokUdaja("Dátum narodenia", Ui.datum(k.datumNarodenia())),
                Ui.riadokUdaja("Vek", k.vek() == null ? "—" : String.valueOf(k.vek())),
                Ui.riadokUdaja("Adresa", Ui.text(k.adresa())),
                Ui.riadokUdaja("Telefón", Ui.text(k.telefon())));
        VBox v = new VBox(16, Ui.spat("Klienti banky", okno::klienti), Ui.hlavicka(k.celeMeno(), uprav),
                profil, Ui.podnadpis("Účty klienta"),
                TabulkaUctov.vytvor(okno, okno.banka().uctyKlienta(okno.klient(), id)));
        if (id != okno.klient().id()) {
            TextField potvrdenie = Ui.textPole("");
            Button zmaz = Ui.tlacidlo("Zmazať klienta", "button-danger");
            zmaz.setOnAction(e -> Ui.bezpecne(okno, () -> {
                if (!Ui.potvrd("Zmazať klienta " + k.celeMeno() + " aj všetky jeho účty?")) return;
                okno.banka().zmazKlienta(okno.klient(), id, potvrdenie.getText());
                okno.oznamPotom("Klient a jeho účty boli zmazané.", false);
                okno.klienti();
            }));
            TitledPane mazanie = new TitledPane("Zmazať klienta a jeho účty",
                    Ui.panel(Ui.pole("Na potvrdenie zopakujte e-mail klienta", potvrdenie), zmaz));
            mazanie.setExpanded(false);
            v.getChildren().add(mazanie);
        }
        return v;
    }
}
