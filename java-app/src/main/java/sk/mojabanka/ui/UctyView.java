package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.Pokyny;

import java.util.List;

/** Prehľad účtov: operátor vidí všetky, majiteľ iba svoje. */
final class UctyView {
    private UctyView() { }

    static Node vytvor(Okno okno) {
        Klient k = okno.klient();
        List<Ucet> ucty = okno.banka().ucty(k);
        VBox v = new VBox(10);

        Button obnov = new Button("Obnoviť");
        obnov.setOnAction(e -> okno.domov());
        if (k.jeOperator()) {
            Button otvor = new Button("Otvoriť účet");
            otvor.setOnAction(e -> okno.novyUcet());
            v.getChildren().add(Ui.hlavicka("Bankové účty", obnov, otvor));
        } else {
            v.getChildren().add(Ui.hlavicka("Moje účty", obnov));
        }
        v.getChildren().add(TabulkaUctov.vytvor(okno, ucty));

        if (!k.jeOperator()) {
            TitledPane vklad = new TitledPane("Vklad na iný účet", PohybForm.vytvor(okno, null, false));
            vklad.setExpanded(false);
            v.getChildren().add(vklad);
        }

        if (k.jeOperator() && !ucty.isEmpty()) {
            String pokyn = Pokyny.novy();
            Button urok = new Button("Pripísať úrok všetkým účtom");
            urok.setOnAction(e -> {
                if (!Ui.potvrd("Naozaj pripísať úrok všetkým účtom v banke?")) return;
                Ui.bezpecne(okno, () -> {
                    boolean ok = okno.banka().urok(k, null, pokyn);
                    okno.oznamPotom(ok ? "Úrok bol pripísaný." : "Tento pokyn už bol spracovaný.", false);
                    okno.domov();
                });
            });
            TitledPane tp = new TitledPane("Hromadné úročenie", new VBox(urok));
            tp.setExpanded(false);
            v.getChildren().add(tp);
        }
        return v;
    }
}
