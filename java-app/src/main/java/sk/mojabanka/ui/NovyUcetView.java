package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.TypUctu;
import sk.mojabanka.model.Ucet;
import sk.mojabanka.service.BankaService;
import sk.mojabanka.service.CisloObsadeneException;

/** Formulár na otvorenie účtu (iba operátor). Číslo účtu sa navrhne automaticky. */
final class NovyUcetView {
    private NovyUcetView() { }

    static Node vytvor(Okno okno, Ucet povodny) {
        boolean novy = povodny == null;
        TextField cislo = Ui.textPole(novy ? okno.banka().dalsieCisloUctu() : povodny.cisloUctu());
        cislo.setEditable(novy);
        ComboBox<Klient> majitel = new ComboBox<>();
        majitel.getItems().addAll(okno.banka().majitelia(okno.klient()));
        if (!novy) {
            // Staršie účty môžu mať za vlastníka aj operátora.
            Klient vlastnik = okno.banka().klient(okno.klient(), povodny.idMajitela());
            if (vlastnik.jeOperator()) majitel.getItems().add(vlastnik);
            majitel.setValue(vlastnik);
        }
        majitel.setPromptText("Vyberte klienta");
        majitel.setConverter(new StringConverter<>() {
            @Override public String toString(Klient k) { return k == null ? "" : k.celeMeno() + " (" + k.email() + ")"; }
            @Override public Klient fromString(String s) { return null; }
        });
        ComboBox<TypUctu> typ = new ComboBox<>();
        typ.getItems().addAll(TypUctu.values());
        typ.setValue(novy ? TypUctu.BEZNY : povodny.typ());
        TextField zostatok = Ui.textPole("0");
        TextField urok = Ui.textPole(novy ? "0" : povodny.urok().toPlainString());
        TextField limit = Ui.textPole(novy ? "0" : povodny.limitPrecerpania().toPlainString());
        TextField urokMinus = Ui.textPole(novy ? "0" : povodny.urokVMinuse().toPlainString());
        limit.disableProperty().bind(typ.valueProperty().isNotEqualTo(TypUctu.MINUS));
        urokMinus.disableProperty().bind(limit.disableProperty());
        Button otvor = new Button(novy ? "Otvoriť účet" : "Uložiť zmeny");

        otvor.setOnAction(e -> {
            Klient m = majitel.getValue();
            if (m == null) { okno.oznam("Vyberte majiteľa účtu.", true); return; }
            try {
                var udaje = new BankaService.NovyUcet(cislo.getText(), m.id(), typ.getValue(),
                        zostatok.getText(), urok.getText(), limit.getText(), urokMinus.getText());
                if (novy) okno.banka().otvorUcet(okno.klient(), udaje);
                else okno.banka().upravUcet(okno.klient(), povodny.cisloUctu(), udaje);
                okno.oznamPotom(novy ? "Účet bol otvorený." : "Zmeny účtu boli uložené.", false);
                okno.detailUctu(cislo.getText().strip());
            } catch (CisloObsadeneException ex) {
                cislo.setText(okno.banka().dalsieCisloUctu());
                okno.oznam(ex.getMessage(), true);
            } catch (RuntimeException ex) {
                okno.oznam(ex.getMessage(), true);
            }
        });

        GridPane form = Ui.formular();
        Ui.pole(form, "Číslo účtu", cislo);
        Ui.pole(form, "Majiteľ", majitel);
        Ui.pole(form, "Typ účtu", typ);
        if (novy) Ui.pole(form, "Počiatočný zostatok (€)", zostatok);
        Ui.pole(form, "Úrok (%)", urok);
        Ui.pole(form, "Limit prečerpania (€)", limit);
        Ui.pole(form, "Úrok v mínuse (%)", urokMinus);
        form.add(otvor, 1, form.getRowCount());
        Button spat = novy ? Ui.spat("prehľad účtov", okno::domov)
                : Ui.spat("detail účtu", () -> okno.detailUctu(povodny.cisloUctu()));
        var panel = Ui.skupina(novy ? "Otvorenie účtu" : "Úprava účtu", form);
        panel.setMaxWidth(520);
        return new VBox(10, spat, panel);
    }
}
