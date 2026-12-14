package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;
import sk.mojabanka.service.BankaException;

/** Detail klienta (iba operátor): profil a jeho účty. */
final class KlientView {
    private KlientView() { }

    static Node vytvor(Okno okno, int id) {
        Klient k = okno.banka().klient(id).orElse(null);
        if (k == null) {
            okno.oznamPotom("Klient sa nenašiel.", true);
            okno.klienti();
            return new VBox();
        }
        VBox profil = Ui.panel(
                Ui.riadokUdaja("ID", String.valueOf(k.id())),
                Ui.riadokUdaja("Rola", k.rola().toString()),
                Ui.riadokUdaja("E-mail", k.email()),
                Ui.riadokUdaja("Dátum narodenia", Ui.datum(k.datumNarodenia())),
                Ui.riadokUdaja("Vek", k.vek() == null ? "—" : String.valueOf(k.vek())),
                Ui.riadokUdaja("Adresa", Ui.text(k.adresa())),
                Ui.riadokUdaja("Telefón", Ui.text(k.telefon())));
        VBox v = new VBox(16, Ui.spat("Klienti banky", okno::klienti), Ui.nadpis(k.celeMeno()), profil,
                Ui.podnadpis("Účty klienta"));
        try {
            v.getChildren().add(TabulkaUctov.vytvor(okno, okno.banka().uctyKlienta(okno.klient(), id)));
        } catch (BankaException e) {
            v.getChildren().add(new Label(e.getMessage()));
        }
        return v;
    }
}
