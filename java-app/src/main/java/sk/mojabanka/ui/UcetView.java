package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.BankaException;
import sk.mojabanka.service.Pokyny;

/** Detail účtu: zostatok, vklad/výber a (pre operátora) úročenie a zrušenie účtu. */
final class UcetView {
    private UcetView() { }

    static Node vytvor(Okno okno, String cisloUctu) {
        Klient k = okno.klient();
        Ucet u;
        try {
            u = okno.banka().ucet(k, cisloUctu);
        } catch (BankaException e) {
            okno.oznamPotom(e.getMessage(), true);
            okno.domov();
            return new VBox();
        }

        Label zostatok = new Label(Ui.suma(u.zostatok()) + " €");
        zostatok.getStyleClass().add("balance-amount");
        if (u.zostatok().signum() < 0) zostatok.getStyleClass().add("minus");
        VBox info = Ui.panel(Ui.podnadpis("Zostatok"), zostatok,
                Ui.riadokUdaja("Číslo účtu", u.cisloUctu()),
                Ui.riadokUdaja("Majiteľ", u.menoMajitela()),
                Ui.riadokUdaja("Úrok", Ui.suma(u.urok()) + " %"));
        if (u.jeMinus()) {
            info.getChildren().addAll(
                    Ui.riadokUdaja("Limit prečerpania", Ui.suma(u.limitPrecerpania()) + " €"),
                    Ui.riadokUdaja("Úrok v mínuse", Ui.suma(u.urokVMinuse()) + " %"));
        }

        boolean operator = k.jeOperator();
        VBox akcie = Ui.panel(Ui.podnadpis(operator ? "Vklad na účet" : "Vklad a výber"),
                PohybForm.vytvor(okno, u.cisloUctu(), k.rola() == Rola.MAJITEL));

        if (operator) {
            String[] pokyn = { Pokyny.novy() };
            Button urok = Ui.tlacidlo("Pripísať úrok", "button-secondary");
            urok.setOnAction(e -> Ui.bezpecne(okno, () -> {
                boolean ok = okno.banka().urok(k, u.cisloUctu(), pokyn[0]);
                pokyn[0] = Pokyny.novy();
                okno.oznamPotom(ok ? "Úrok bol pripísaný." : "Tento pokyn už bol spracovaný.", false);
                okno.detailUctu(u.cisloUctu());
            }));
            TitledPane urocenie = new TitledPane("Úročenie účtu", new VBox(urok));
            urocenie.setExpanded(false);

            TextField potvrdenie = Ui.textPole("");
            Button zrus = Ui.tlacidlo("Zrušiť účet", "button-danger");
            zrus.setOnAction(e -> {
                if (!Ui.potvrd("Naozaj zrušiť účet " + u.cisloUctu() + "? Túto akciu nemožno vrátiť.")) return;
                Ui.bezpecne(okno, () -> {
                    okno.banka().zrusUcet(k, u.cisloUctu(), potvrdenie.getText());
                    okno.oznamPotom("Účet bol zrušený.", false);
                    okno.domov();
                });
            });
            TitledPane rusenie = new TitledPane("Zrušenie účtu",
                    new VBox(10, Ui.pole("Na potvrdenie zopakujte číslo účtu", potvrdenie), zrus));
            rusenie.setExpanded(false);
            akcie.getChildren().addAll(urocenie, rusenie);
        }

        HBox.setHgrow(info, Priority.ALWAYS);
        HBox.setHgrow(akcie, Priority.ALWAYS);
        info.setMaxWidth(Double.MAX_VALUE);
        akcie.setMaxWidth(Double.MAX_VALUE);
        info.setMinWidth(0);
        akcie.setMinWidth(0);
        HBox panely = new HBox(20, info, akcie);
        panely.setFillHeight(false);
        return new VBox(16, Ui.spat("Prehľad účtov", okno::domov), Ui.nadpis(u.typ().toString()), panely);
    }
}
