package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import sk.mojabanka.model.Rola;
import sk.mojabanka.service.BankaService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Formulár na pridanie klienta (iba operátor). */
final class NovyKlientView {
    private NovyKlientView() { }

    static Node vytvor(Okno okno) {
        TextField meno = Ui.textPole(""), priezvisko = Ui.textPole(""), email = Ui.textPole("");
        PasswordField heslo = new PasswordField();
        ComboBox<Rola> rola = new ComboBox<>();
        rola.getItems().addAll(Rola.values());
        rola.setValue(Rola.MAJITEL);
        DatePicker datum = new DatePicker();
        datum.setEditable(true);
        datum.setPromptText("dd.mm.rrrr");
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd.MM.yyyy");
        datum.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate d) { return d == null ? "" : f.format(d); }
            @Override public LocalDate fromString(String s) {
                if (s == null || s.isBlank()) return null;
                try { return LocalDate.parse(s.strip(), f); } catch (DateTimeParseException e) { return null; }
            }
        });
        datum.setDayCellFactory(p -> new DateCell() {
            @Override public void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setDisable(empty || d.isAfter(LocalDate.now()));
            }
        });
        TextField adresa = Ui.textPole(""), telefon = Ui.textPole("");
        Button pridaj = Ui.tlacidlo("Pridať klienta", "button-primary");

        pridaj.setOnAction(e -> {
            String text = datum.getEditor().getText();
            if (!text.isBlank() && datum.getConverter().fromString(text) == null) {
                okno.oznam("Skontrolujte dátum narodenia (formát dd.mm.rrrr).", true);
                return;
            }
            LocalDate d = text.isBlank() ? null : datum.getConverter().fromString(text);
            var n = new BankaService.NovyKlient(meno.getText(), priezvisko.getText(), email.getText(),
                    heslo.getText(), rola.getValue(), d == null ? "" : d.toString(), adresa.getText(), telefon.getText());
            Ui.naPozadi(pridaj, () -> okno.banka().pridajKlienta(okno.klient(), n), id -> {
                okno.oznamPotom("Klient bol pridaný.", false);
                okno.detailKlienta(id);
            }, ex -> okno.oznam(ex.getMessage(), true));
        });

        VBox form = Ui.panel(Ui.pole("Meno", meno), Ui.pole("Priezvisko", priezvisko), Ui.pole("E-mail", email),
                Ui.pole("Heslo", heslo), Ui.pole("Rola", rola),
                Ui.pole("Dátum narodenia (voliteľné)", datum),
                Ui.pole("Adresa (voliteľné)", adresa), Ui.pole("Telefón (voliteľné)", telefon), pridaj);
        form.setMaxWidth(520);
        return new VBox(16, Ui.spat("Klienti banky", okno::klienti), Ui.nadpis("Nový klient"), form);
    }
}
