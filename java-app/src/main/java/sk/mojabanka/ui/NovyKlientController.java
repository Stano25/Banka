package sk.mojabanka.ui;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.converter.LocalDateStringConverter;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;
import sk.mojabanka.service.BankaService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/** Jeden formulár pre nový profil aj úpravu existujúceho klienta. */
public class NovyKlientController {
    @FXML private TitledPane panel;
    @FXML private Button spatBtn;
    @FXML private Button ulozBtn;
    private HlavneOknoController okno;

    @FXML private TextField meno;
    @FXML private TextField priezvisko;
    @FXML private TextField email;
    @FXML private TextField adresa;
    @FXML private TextField telefon;
    @FXML private PasswordField heslo;
    @FXML private Label hesloPopis;
    @FXML private Label rolaPopis;
    @FXML private ComboBox<Rola> rola;
    @FXML private DatePicker datum;
    private Klient klient;

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    void nastav(HlavneOknoController okno, Klient klient) {
        this.okno = okno;
        this.klient = klient;
        rola.getItems().addAll(Rola.values());
        rola.setValue(Rola.MAJITEL);

        datum.setConverter(new LocalDateStringConverter(DATUM, DATUM));
        datum.setDayCellFactory(p -> new DateCell() {
            @Override public void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setDisable(empty || d == null || d.isAfter(LocalDate.now()));
            }
        });

        if (klient != null) {
            panel.setText("Úprava klienta");
            ulozBtn.setText("Uložiť zmeny");
            spatBtn.setText("Späť na detail klienta");
            Ui.zobraz(heslo, false);
            Ui.zobraz(hesloPopis, false);
            Ui.zobraz(rola, false);
            Ui.zobraz(rolaPopis, false);
            meno.setText(klient.meno());
            priezvisko.setText(klient.priezvisko());
            email.setText(klient.email());
            datum.setValue(klient.datumNarodenia());
            if (klient.adresa() != null) {
                adresa.setText(klient.adresa());
            }
            if (klient.telefon() != null) {
                telefon.setText(klient.telefon());
            }
        }
    }

    @FXML
    private void spat() {
        if (klient == null) {
            okno.klienti();
        } else {
            okno.detailKlienta(klient.id());
        }
    }

    @FXML
    private void uloz() {
        Klient operator = okno.klient();
        boolean novy = klient == null;
        String text = datum.getEditor().getText().strip();
        String iso = "";
        try {
            if (!text.isEmpty()) {
                iso = LocalDate.parse(text, DATUM).toString();
            }
        } catch (DateTimeParseException ex) {
            okno.oznam("Skontrolujte dátum narodenia (dd.mm.rrrr).", true);
            return;
        }
        var udaje = new BankaService.UdajeKlienta(meno.getText(), priezvisko.getText(), email.getText(),
                iso, adresa.getText(), telefon.getText());
        // Hodnoty ovládačov čítame na vlákne JavaFX, hash vypočítame na pozadí.
        String zadaneHeslo = heslo.getText();
        Rola vyber = rola.getValue();
        Ui.naPozadi(ulozBtn, () -> {
            if (novy) {
                return okno.banka().pridajKlienta(operator, udaje, vyber, zadaneHeslo);
            }
            okno.banka().upravKlienta(operator, klient.id(), udaje);
            return klient.id();
        }, id -> {
            if (novy) {
                okno.oznamPotom("Klient bol pridaný.", false);
            } else {
                okno.oznamPotom("Údaje klienta boli uložené.", false);
            }
            okno.detailKlienta(id);
        }, ex -> okno.oznam(ex.getMessage(), true));
    }
}
