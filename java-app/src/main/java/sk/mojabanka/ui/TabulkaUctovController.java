package sk.mojabanka.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Ucet;

import java.math.BigDecimal;
import java.util.List;

/** Tabuľka účtov (kliknutím na číslo účtu sa otvorí detail) - zdieľaná obrazovkami účtov a klienta. */
public class TabulkaUctovController {
    @FXML private TableView<Ucet> ucty;
    @FXML private TableColumn<Ucet, String> cislo;
    @FXML private TableColumn<Ucet, String> majitel;
    @FXML private TableColumn<Ucet, String> typ;
    @FXML private TableColumn<Ucet, BigDecimal> zostatok;

    void nastav(HlavneOknoController okno, List<Ucet> zoznam) {
        ucty.setItems(FXCollections.observableArrayList(zoznam));
        cislo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().cisloUctu()));
        cislo.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                Button h = new Button(item);
                h.setOnAction(e -> okno.detailUctu(item));
                setGraphic(h);
            }
        });

        majitel.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().menoMajitela()));

        typ.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().typ().toString()));

        // Triedime podľa čísla, formát s menou patrí iba do zobrazenia bunky.
        zostatok.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().zostatok()));
        zostatok.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal suma, boolean empty) {
                super.updateItem(suma, empty);
                setAlignment(Pos.CENTER_RIGHT);
                if (empty || suma == null) {
                    setText(null);
                } else {
                    setText(Ui.suma(suma) + " €");
                }
            }
        });

        ucty.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        nastavVysku(ucty);
    }

    /** Pri dlhom zozname necháme posúvanie na TableView. */
    static void nastavVysku(TableView<?> t) {
        int riadky = Math.min(14, Math.max(t.getItems().size(), 2));
        t.setPrefHeight(riadky * t.getFixedCellSize() + 28 + 16);   // + rezerva pre vodorovný posuvník
        t.setMinHeight(t.getPrefHeight());
        t.setMaxHeight(t.getPrefHeight());
    }
}
