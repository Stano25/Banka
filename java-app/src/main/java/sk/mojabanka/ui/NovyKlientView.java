package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.util.converter.LocalDateStringConverter;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;
import sk.mojabanka.service.BankaService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** Jeden formulár pre nový profil aj úpravu existujúceho klienta. */
final class NovyKlientView {
    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    private NovyKlientView() { }

    static Node vytvor(Okno okno, Klient klient) {
        boolean novy = klient == null;
        Klient operator = okno.klient();
        TextField meno = Ui.textPole(novy ? "" : klient.meno());
        TextField priezvisko = Ui.textPole(novy ? "" : klient.priezvisko());
        TextField email = Ui.textPole(novy ? "" : klient.email());
        TextField adresa = Ui.textPole(novy ? "" : klient.adresa());
        TextField telefon = Ui.textPole(novy ? "" : klient.telefon());
        PasswordField heslo = new PasswordField();
        ComboBox<Rola> rola = new ComboBox<>();
        rola.getItems().addAll(Rola.values());
        rola.setValue(Rola.MAJITEL);

        DatePicker datum = new DatePicker(novy ? null : klient.datumNarodenia());
        datum.setPromptText("dd.mm.rrrr");
        datum.setConverter(new LocalDateStringConverter(DATUM, DATUM));
        datum.setDayCellFactory(p -> new DateCell() {
            @Override public void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setDisable(empty || d == null || d.isAfter(LocalDate.now()));
            }
        });

        Button uloz = new Button(novy ? "Pridať klienta" : "Uložiť zmeny");
        uloz.setOnAction(e -> {
            String text = datum.getEditor().getText().strip();
            String iso;
            try {
                iso = text.isEmpty() ? "" : LocalDate.parse(text, DATUM).toString();
            } catch (DateTimeParseException ex) {
                okno.oznam("Skontrolujte dátum narodenia (dd.mm.rrrr).", true);
                return;
            }
            var udaje = new BankaService.UdajeKlienta(meno.getText(), priezvisko.getText(), email.getText(),
                    iso, adresa.getText(), telefon.getText());
            // Hodnoty ovládačov čítame na vlákne JavaFX, hash vypočítame na pozadí.
            String zadaneHeslo = heslo.getText();
            Rola vyber = rola.getValue();
            Ui.naPozadi(uloz, () -> {
                if (novy) return okno.banka().pridajKlienta(operator, udaje, vyber, zadaneHeslo);
                okno.banka().upravKlienta(operator, klient.id(), udaje);
                return klient.id();
            }, id -> {
                okno.oznamPotom(novy ? "Klient bol pridaný." : "Údaje klienta boli uložené.", false);
                okno.detailKlienta(id);
            }, ex -> okno.oznam(ex.getMessage(), true));
        });

        GridPane form = Ui.formular();
        Ui.pole(form, "Meno", meno);
        Ui.pole(form, "Priezvisko", priezvisko);
        Ui.pole(form, "E-mail", email);
        if (novy) {
            Ui.pole(form, "Heslo", heslo);
            Ui.pole(form, "Rola", rola);
        }
        Ui.pole(form, "Dátum narodenia (voliteľné)", datum);
        Ui.pole(form, "Adresa (voliteľné)", adresa);
        Ui.pole(form, "Telefón (voliteľné)", telefon);
        form.add(uloz, 1, form.getRowCount());
        Button spat = novy ? Ui.spat("zoznam klientov", okno::klienti)
                : Ui.spat("detail klienta", () -> okno.detailKlienta(klient.id()));
        TitledPane panel = Ui.skupina(novy ? "Nový klient" : "Úprava klienta", form);
        panel.setMaxWidth(520);
        return new VBox(10, spat, panel);
    }
}
