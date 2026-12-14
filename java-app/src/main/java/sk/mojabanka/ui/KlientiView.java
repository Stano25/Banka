package sk.mojabanka.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;

import java.util.List;

/** Zoznam klientov (iba operátor): filter podľa roly a zoradenie kliknutím na hlavičku stĺpca. */
final class KlientiView {
    private KlientiView() { }

    private static final class Stav {
        Rola rola;
        String kluc = "priezvisko";
        boolean zostupne;
    }

    static Node vytvor(Okno okno) {
        Stav stav = new Stav();
        TableView<Klient> t = new TableView<>();
        Label pocet = new Label();
        pocet.getStyleClass().add("small-count");

        t.getColumns().addAll(List.of(
                stlpec("id", "ID", k -> String.valueOf(k.id())),
                odkaz(okno),
                stlpec("priezvisko", "Priezvisko", Klient::priezvisko),
                stlpec("email", "E-mail", Klient::email),
                stlpec("rola", "Rola", k -> k.rola().toString()),
                stlpec("vek", "Vek", k -> k.vek() == null ? "—" : String.valueOf(k.vek())),
                stlpec(null, "Dátum narodenia", k -> Ui.datum(k.datumNarodenia())),
                stlpec(null, "Adresa", k -> Ui.text(k.adresa())),
                stlpec(null, "Telefón", k -> Ui.text(k.telefon()))));
        // Pevné šírky (súčet ~ šírka stránky); pri užšom okne sa objaví vodorovný posuvník.
        double[] sirky = { 40, 80, 95, 200, 80, 50, 105, 160, 130 };
        for (int i = 0; i < sirky.length; i++) t.getColumns().get(i).setPrefWidth(sirky[i]);
        t.setPlaceholder(new Label("Žiadni klienti."));
        t.setSortPolicy(tabulka -> true);           // radí databáza, nie tabuľka

        Runnable nacitaj = () -> {
            List<Klient> zoznam = okno.banka().klienti(okno.klient(), stav.rola, stav.kluc, stav.zostupne);
            t.getItems().setAll(zoznam);
            pocet.setText(String.valueOf(zoznam.size()));
            TabulkaUctov.nastavVysku(t);
        };

        // Počiatočné zoradenie podľa priezviska (bez predčasného načítania).
        for (TableColumn<Klient, ?> c : t.getColumns()) {
            if ("priezvisko".equals(c.getId())) t.getSortOrder().add(c);
        }
        Runnable zmenaZoradenia = () -> {
            if (t.getSortOrder().isEmpty()) {
                stav.kluc = "priezvisko";
                stav.zostupne = false;
            } else {
                TableColumn<Klient, ?> c = t.getSortOrder().get(0);
                stav.kluc = c.getId();
                stav.zostupne = c.getSortType() == TableColumn.SortType.DESCENDING;
            }
            Ui.bezpecne(okno, nacitaj);
        };
        t.getSortOrder().addListener((ListChangeListener<TableColumn<Klient, ?>>) ch -> zmenaZoradenia.run());
        for (TableColumn<Klient, ?> c : t.getColumns()) {
            c.sortTypeProperty().addListener((o, a, b) -> zmenaZoradenia.run());
        }

        // Filter podľa roly
        HBox filter = new HBox(4);
        Object[][] moznosti = { { "Všetci", null }, { "Majitelia účtov", Rola.MAJITEL }, { "Operátori", Rola.OPERATOR } };
        for (Object[] m : moznosti) {
            Button b = new Button((String) m[0]);
            b.getStyleClass().addAll("button", "tab-btn");
            if (m[1] == stav.rola) b.getStyleClass().add("active");
            b.setOnAction(e -> {
                stav.rola = (Rola) m[1];
                filter.getChildren().forEach(n -> n.getStyleClass().remove("active"));
                b.getStyleClass().add("active");
                Ui.bezpecne(okno, nacitaj);
            });
            filter.getChildren().add(b);
        }

        Button novy = Ui.tlacidlo("Pridať klienta", "button-primary");
        novy.setOnAction(e -> okno.novyKlient());
        HBox hlavicka = Ui.hlavicka("Klienti banky", pocet, novy);

        Ui.bezpecne(okno, nacitaj);
        return new VBox(16, hlavicka, filter, t);
    }

    private static TableColumn<Klient, String> stlpec(String kluc, String nazov,
                                                      java.util.function.Function<Klient, String> f) {
        TableColumn<Klient, String> c = new TableColumn<>(nazov);
        c.setId(kluc);
        c.setSortable(kluc != null);
        c.setCellValueFactory(v -> new SimpleStringProperty(f.apply(v.getValue())));
        return c;
    }

    /** Stĺpec Meno s odkazom na detail klienta. */
    private static TableColumn<Klient, String> odkaz(Okno okno) {
        TableColumn<Klient, String> c = stlpec("meno", "Meno", Klient::meno);
        c.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    return;
                }
                Klient k = getTableRow().getItem();
                Hyperlink h = new Hyperlink(item);
                h.setOnAction(e -> okno.detailKlienta(k.id()));
                setGraphic(h);
                setAlignment(Pos.CENTER_LEFT);
            }
        });
        return c;
    }
}
