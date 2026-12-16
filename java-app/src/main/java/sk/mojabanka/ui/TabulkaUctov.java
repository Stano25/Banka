package sk.mojabanka.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import sk.mojabanka.model.Ucet;

import java.math.BigDecimal;
import java.util.List;

/** Tabuľka účtov (kliknutím na číslo účtu sa otvorí detail) - zdieľaná obrazovkami účtov a klienta. */
final class TabulkaUctov {
    private TabulkaUctov() { }

    static TableView<Ucet> vytvor(Okno okno, List<Ucet> ucty) {
        TableView<Ucet> t = new TableView<>(FXCollections.observableArrayList(ucty));

        TableColumn<Ucet, String> cislo = new TableColumn<>("Číslo účtu");
        cislo.setMinWidth(170);
        cislo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().cisloUctu()));
        cislo.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); return; }
                Button h = new Button(item);
                h.setOnAction(e -> okno.detailUctu(item));
                setGraphic(h);
            }
        });

        TableColumn<Ucet, String> majitel = new TableColumn<>("Majiteľ");
        majitel.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().menoMajitela()));

        TableColumn<Ucet, String> typ = new TableColumn<>("Typ účtu");
        typ.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().typ().toString()));

        // Triedime podľa čísla, formát s menou patrí iba do zobrazenia bunky.
        TableColumn<Ucet, BigDecimal> zostatok = new TableColumn<>("Zostatok");
        zostatok.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().zostatok()));
        zostatok.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal suma, boolean empty) {
                super.updateItem(suma, empty);
                setAlignment(Pos.CENTER_RIGHT);
                setText(empty || suma == null ? null : Ui.suma(suma) + " €");
            }
        });

        t.getColumns().addAll(List.of(cislo, majitel, typ, zostatok));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setPlaceholder(new Label("Žiadne otvorené účty."));
        nastavVysku(t);
        return t;
    }

    /** Pri dlhom zozname necháme posúvanie na TableView. */
    static void nastavVysku(TableView<?> t) {
        t.setFixedCellSize(32);
        int riadky = Math.min(14, Math.max(t.getItems().size(), 2));
        t.setPrefHeight(riadky * t.getFixedCellSize() + 28 + 16);   // + rezerva pre vodorovný posuvník
        t.setMinHeight(t.getPrefHeight());
        t.setMaxHeight(t.getPrefHeight());
    }
}
