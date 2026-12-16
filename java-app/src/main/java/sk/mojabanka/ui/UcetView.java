package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.Pokyny;

/** Detail účtu: zostatok, vklad/výber a (pre operátora) úročenie a zrušenie účtu. */
final class UcetView {
    private UcetView() { }

    static Node vytvor(Okno okno, String cisloUctu) {
        Klient k = okno.klient();
        Ucet u = okno.banka().ucet(k, cisloUctu);
        HBox nadpis = Ui.hlavicka(u.typ().toString(), Ui.spat("prehľad účtov", okno::domov));
        if (k.jeOperator()) {
            Button uprav = new Button("Upraviť účet");
            uprav.setOnAction(e -> okno.upravUcet(cisloUctu));
            nadpis.getChildren().add(uprav);
        }

        GridPane udaje = Ui.formular();
        Ui.udaj(udaje, "Číslo účtu", u.cisloUctu());
        Ui.udaj(udaje, "Majiteľ", u.menoMajitela());
        Ui.udaj(udaje, "Zostatok", Ui.suma(u.zostatok()) + " €");
        Ui.udaj(udaje, "Úrok", Ui.suma(u.urok()) + " %");
        if (u.jeMinus()) {
            Ui.udaj(udaje, "Limit prečerpania", Ui.suma(u.limitPrecerpania()) + " €");
            Ui.udaj(udaje, "Úrok v mínuse", Ui.suma(u.urokVMinuse()) + " %");
        }
        TitledPane info = Ui.skupina("Údaje o účte", udaje);
        boolean operator = k.jeOperator();
        VBox akcie = new VBox(8, Ui.skupina(operator ? "Vklad na účet" : "Vklad a výber",
                PohybForm.vytvor(okno, u.cisloUctu(), k.rola() == Rola.MAJITEL)));

        if (operator) {
            String pokyn = Pokyny.novy();
            Button urok = new Button("Pripísať úrok");
            urok.setOnAction(e -> Ui.bezpecne(okno, () -> {
                boolean ok = okno.banka().urok(k, u.cisloUctu(), pokyn);
                okno.oznamPotom(ok ? "Úrok bol pripísaný." : "Tento pokyn už bol spracovaný.", false);
                okno.detailUctu(u.cisloUctu());
            }));
            TitledPane urocenie = new TitledPane("Úročenie účtu", new VBox(urok));
            urocenie.setExpanded(false);

            TextField potvrdenie = new TextField();
            Button zrus = new Button("Zrušiť účet");
            zrus.setOnAction(e -> {
                if (!Ui.potvrd("Naozaj zrušiť účet " + u.cisloUctu() + "? Túto akciu nemožno vrátiť.")) return;
                Ui.bezpecne(okno, () -> {
                    okno.banka().zrusUcet(k, u.cisloUctu(), potvrdenie.getText());
                    okno.oznamPotom("Účet bol zrušený.", false);
                    okno.domov();
                });
            });
            TitledPane rusenie = new TitledPane("Zrušenie účtu",
                    new VBox(8, new Label("Na potvrdenie zopakujte číslo účtu"), potvrdenie, zrus));
            rusenie.setExpanded(false);
            akcie.getChildren().addAll(urocenie, rusenie);
        }

        HBox.setHgrow(info, Priority.ALWAYS);
        HBox.setHgrow(akcie, Priority.ALWAYS);
        info.setMaxWidth(Double.MAX_VALUE);
        akcie.setMaxWidth(Double.MAX_VALUE);
        info.setMinWidth(0);
        akcie.setMinWidth(0);
        HBox panely = new HBox(12, info, akcie);
        panely.setFillHeight(false);
        return new VBox(10, nadpis, panely);
    }
}
