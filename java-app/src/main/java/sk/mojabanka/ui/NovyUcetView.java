package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.TypUctu;
import sk.mojabanka.service.BankaService;
import sk.mojabanka.service.CisloObsadeneException;

/** Formulár na otvorenie účtu (iba operátor). Číslo účtu sa navrhne automaticky. */
final class NovyUcetView {
    private NovyUcetView() { }

    static Node vytvor(Okno okno) {
        TextField cislo = Ui.textPole(okno.banka().dalsieCisloUctu());
        ComboBox<Klient> majitel = new ComboBox<>();
        majitel.getItems().addAll(okno.banka().majitelia(okno.klient()));
        majitel.setPromptText("Vyberte klienta");
        majitel.setConverter(new StringConverter<>() {
            @Override public String toString(Klient k) { return k == null ? "" : k.celeMeno() + " (" + k.email() + ")"; }
            @Override public Klient fromString(String s) { return null; }
        });
        ComboBox<TypUctu> typ = new ComboBox<>();
        typ.getItems().addAll(TypUctu.values());
        typ.setValue(TypUctu.BEZNY);
        TextField zostatok = Ui.textPole("0"), urok = Ui.textPole("0");
        TextField limit = Ui.textPole("0"), urokMinus = Ui.textPole("0");
        limit.setDisable(true);
        urokMinus.setDisable(true);
        typ.valueProperty().addListener((o, a, b) -> {
            boolean minus = b == TypUctu.MINUS;
            limit.setDisable(!minus);
            urokMinus.setDisable(!minus);
        });
        Button otvor = Ui.tlacidlo("Otvoriť účet", "button-primary");

        otvor.setOnAction(e -> {
            Klient m = majitel.getValue();
            if (m == null) { okno.oznam("Vyberte majiteľa účtu.", true); return; }
            try {
                String ucet = okno.banka().otvorUcet(okno.klient(), new BankaService.NovyUcet(cislo.getText(), m.id(),
                        typ.getValue(), zostatok.getText(), urok.getText(), limit.getText(), urokMinus.getText()));
                okno.oznamPotom("Účet bol otvorený.", false);
                okno.detailUctu(ucet);
            } catch (CisloObsadeneException ex) {
                cislo.setText(okno.banka().dalsieCisloUctu());
                okno.oznam(ex.getMessage(), true);
            } catch (RuntimeException ex) {
                okno.oznam(ex.getMessage(), true);
            }
        });

        VBox fieldset = Ui.panel(Ui.podnadpis("Pre účet s prečerpaním"),
                Ui.pole("Limit prečerpania (€)", limit), Ui.pole("Úrok v mínuse (%)", urokMinus));
        VBox form = Ui.panel(Ui.pole("Číslo účtu", cislo), Ui.pole("Majiteľ", majitel), Ui.pole("Typ účtu", typ),
                Ui.pole("Počiatočný zostatok (€)", zostatok), Ui.pole("Úrok (%)", urok), fieldset, otvor);
        form.setMaxWidth(520);
        return new VBox(16, Ui.spat("Prehľad účtov", okno::domov), Ui.nadpis("Otvorenie účtu"), form);
    }
}
