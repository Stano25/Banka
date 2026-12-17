package sk.mojabanka.ui;

import javafx.scene.Node;
import javafx.scene.control.*;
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

/** Spoločné pomôcky pre obrazovky: formátovanie údajov a oznamy. */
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

    static String datum(LocalDate d) {
        if (d == null) {
            return "—";
        }
        return DATUM.format(d);
    }

    static String vek(Integer roky) {
        if (roky == null) {
            return "—";
        }
        return roky.toString();
    }

    static String text(String s) {
        if (s == null || s.isBlank()) {
            return "—";
        }
        return s;
    }

    static void zobraz(Node prvok, boolean viditelny) {
        prvok.setVisible(viditelny);
        prvok.setManaged(viditelny);
    }

    static void vysledokPokynu(HlavneOknoController okno, boolean vykonane, String sprava) {
        if (vykonane) {
            okno.oznamPotom(sprava, false);
        } else {
            okno.oznamPotom("Tento pokyn už bol spracovaný.", false);
        }
    }

    static boolean potvrd(String sprava) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, sprava, ButtonType.OK, ButtonType.CANCEL);
        a.setHeaderText("Potvrdenie");
        Optional<ButtonType> v = a.showAndWait();
        return v.isPresent() && v.get() == ButtonType.OK;
    }

    /** Spustí akciu a chybu zobrazí ako oznam. Vráti true, ak akcia prebehla bez chyby. */
    static boolean bezpecne(HlavneOknoController okno, Runnable akcia) {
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
        if (tlacidlo.isDisabled()) {
            return;
        }
        Node root = tlacidlo.getScene().getRoot();
        root.setDisable(true);
        Thread t = new Thread(() -> {
            try {
                T vysledok = praca.get();
                javafx.application.Platform.runLater(() -> {
                    root.setDisable(false);
                    ked.accept(vysledok);
                });
            } catch (RuntimeException e) {
                javafx.application.Platform.runLater(() -> {
                    root.setDisable(false);
                    chyba.accept(e);
                });
            }
        }, "banka-praca");
        t.setDaemon(true);
        t.start();
    }

}
