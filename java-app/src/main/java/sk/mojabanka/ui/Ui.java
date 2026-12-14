package sk.mojabanka.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import sk.mojabanka.service.BankaException;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Spoločné pomôcky pre obrazovky: formátovanie a malé stavebné prvky. */
final class Ui {
    private static final DecimalFormat SUMA;
    static {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.ROOT);
        sym.setGroupingSeparator(' ');
        sym.setDecimalSeparator(',');
        SUMA = new DecimalFormat("#,##0.00", sym);
    }
    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private Ui() { }

    /** 1250.5 -> "1 250,50" (ako filter |suma| vo webe). */
    static String suma(BigDecimal v) {
        synchronized (SUMA) { return SUMA.format(v); }
    }

    static String datum(LocalDate d) { return d == null ? "—" : DATUM.format(d); }

    static String text(String s) { return s == null || s.isBlank() ? "—" : s; }

    static Label nadpis(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("h1");
        l.setWrapText(true);
        return l;
    }

    static Label podnadpis(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("h2");
        return l;
    }

    static Button tlacidlo(String text, String styl) {
        Button b = new Button(text);
        b.getStyleClass().add(styl);
        return b;
    }

    static Button spat(String text, Runnable akcia) {
        Button b = new Button("← " + text);
        b.getStyleClass().add("link-back");
        b.setStyle("-fx-background-color: transparent;");
        b.setOnAction(e -> akcia.run());
        return b;
    }

    static VBox panel(Node... deti) {
        VBox p = new VBox(12, deti);
        p.getStyleClass().add("panel");
        return p;
    }

    static VBox pole(String popis, Control ovladac) {
        Label l = new Label(popis);
        l.getStyleClass().add("field-label");
        ovladac.setMaxWidth(Double.MAX_VALUE);
        return new VBox(4, l, ovladac);
    }

    static TextField textPole(String hodnota) {
        return new TextField(hodnota == null ? "" : hodnota);
    }

    static HBox riadokUdaja(String nazov, String hodnota) {
        Label n = new Label(nazov);
        n.getStyleClass().add("dt");
        n.setMinWidth(150);
        Label h = new Label(hodnota);
        h.getStyleClass().add("dd");
        h.setWrapText(true);
        return new HBox(10, n, h);
    }

    static HBox hlavicka(String nadpis, Node... vpravo) {
        Region medzera = new Region();
        HBox.setHgrow(medzera, Priority.ALWAYS);
        HBox h = new HBox(12, nadpis(nadpis), medzera);
        h.getChildren().addAll(vpravo);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    static boolean potvrd(String sprava) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, sprava, ButtonType.OK, ButtonType.CANCEL);
        a.setHeaderText("Potvrdenie");
        Optional<ButtonType> v = a.showAndWait();
        return v.isPresent() && v.get() == ButtonType.OK;
    }

    /** Spustí akciu a chybu zobrazí ako oznam. Vráti true, ak akcia prebehla bez chyby. */
    static boolean bezpecne(Okno okno, Runnable akcia) {
        try {
            akcia.run();
            return true;
        } catch (BankaException e) {
            okno.oznam(e.getMessage(), true);
        } catch (RuntimeException e) {
            okno.oznam("Neočakávaná chyba: " + e.getMessage(), true);
        }
        return false;
    }

    /** Pomalú operáciu (PBKDF2 hashovanie) spustí mimo vlákna UI; tlačidlo je počas nej vypnuté. */
    static <T> void naPozadi(Button tlacidlo, Supplier<T> praca, Consumer<T> ked, Consumer<RuntimeException> chyba) {
        // Počas hashovania sa nedá znovu odoslať formulár ani prepnúť identitu.
        if (tlacidlo.isDisabled()) return;
        Node root = tlacidlo.getScene().getRoot();
        root.setDisable(true);
        Thread t = new Thread(() -> {
            try {
                T vysledok = praca.get();
                javafx.application.Platform.runLater(() -> { root.setDisable(false); ked.accept(vysledok); });
            } catch (RuntimeException e) {
                javafx.application.Platform.runLater(() -> { root.setDisable(false); chyba.accept(e); });
            }
        }, "banka-praca");
        t.setDaemon(true);
        t.start();
    }

}
