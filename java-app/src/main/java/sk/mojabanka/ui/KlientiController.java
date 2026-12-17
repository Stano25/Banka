package sk.mojabanka.ui;

import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import sk.mojabanka.model.Klient;
import sk.mojabanka.model.Rola;

import java.util.Locale;

public class KlientiController {
    @FXML private Label pocet;
    @FXML private ComboBox<String> filter;
    @FXML private TextField hladat;
    @FXML private TableView<Klient> klienti;
    @FXML private TableColumn<Klient, String> id;
    @FXML private TableColumn<Klient, String> meno;
    @FXML private TableColumn<Klient, String> priezvisko;
    @FXML private TableColumn<Klient, String> email;
    @FXML private TableColumn<Klient, String> rola;
    @FXML private TableColumn<Klient, String> vek;
    @FXML private TableColumn<Klient, String> datum;
    @FXML private TableColumn<Klient, String> adresa;
    @FXML private TableColumn<Klient, String> telefon;

    private HlavneOknoController okno;
    private final ObservableList<Klient> data = FXCollections.observableArrayList();
    private final FilteredList<Klient> vysledky = new FilteredList<>(data);

    @FXML
    private void initialize() {
        nastavStlpce();
        klienti.setItems(vysledky);
        klienti.setRowFactory(tabulka -> {
            TableRow<Klient> riadok = new TableRow<>();
            riadok.setOnMouseClicked(e -> {
                if (!riadok.isEmpty() && e.getClickCount() == 2) {
                    okno.detailKlienta(riadok.getItem().id());
                }
            });
            return riadok;
        });
        filter.getItems().addAll("Všetci", "Majitelia účtov", "Operátori");
        filter.getSelectionModel().selectFirst();
        filter.setOnAction(e -> obnov());
        hladat.textProperty().addListener((o, pred, teraz) -> vyhladaj(teraz));
        pocet.textProperty().bind(Bindings.size(vysledky).asString("Počet klientov: %d"));
        vysledky.addListener((ListChangeListener<Klient>) zmena -> TabulkaUctovController.nastavVysku(klienti));
        TabulkaUctovController.nastavVysku(klienti);
    }

    void nastav(HlavneOknoController okno) {
        this.okno = okno;
        // Podľa zvoleného stĺpca zoradí výsledky databáza.
        klienti.setSortPolicy(t -> Ui.bezpecne(okno, this::nacitajData));
        klienti.getSortOrder().add(priezvisko);
    }

    private void nastavStlpce() {
        id.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().id())));
        meno.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().meno()));
        priezvisko.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().priezvisko()));
        email.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().email()));
        rola.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().rola().toString()));
        vek.setCellValueFactory(c -> new SimpleStringProperty(Ui.vek(c.getValue().vek())));
        datum.setCellValueFactory(c -> new SimpleStringProperty(Ui.datum(c.getValue().datumNarodenia())));
        adresa.setCellValueFactory(c -> new SimpleStringProperty(Ui.text(c.getValue().adresa())));
        telefon.setCellValueFactory(c -> new SimpleStringProperty(Ui.text(c.getValue().telefon())));
        meno.setCellFactory(stlpec -> new TableCell<>() {
            @Override
            protected void updateItem(String text, boolean prazdny) {
                super.updateItem(text, prazdny);
                if (prazdny || text == null) {
                    setGraphic(null);
                    return;
                }
                Button otvor = new Button(text);
                otvor.setOnAction(e -> okno.detailKlienta(getTableRow().getItem().id()));
                setGraphic(otvor);
            }
        });
    }

    private void nacitajData() {
        Rola vybranaRola = null;
        int pozicia = filter.getSelectionModel().getSelectedIndex();
        if (pozicia == 1) {
            vybranaRola = Rola.MAJITEL;
        } else if (pozicia == 2) {
            vybranaRola = Rola.OPERATOR;
        }
        String kluc = "priezvisko";
        boolean zostupne = false;
        if (!klienti.getSortOrder().isEmpty()) {
            TableColumn<Klient, ?> stlpec = klienti.getSortOrder().get(0);
            kluc = stlpec.getId();
            zostupne = stlpec.getSortType() == TableColumn.SortType.DESCENDING;
        }
        data.setAll(okno.banka().klienti(okno.klient(), vybranaRola, kluc, zostupne));
    }

    private void vyhladaj(String text) {
        String hladane = text.strip().toLowerCase(Locale.ROOT);
        vysledky.setPredicate(k -> {
            String udaje = k.celeMeno() + " " + k.email() + " " + Ui.text(k.telefon());
            return udaje.toLowerCase(Locale.ROOT).contains(hladane);
        });
    }

    @FXML
    private void obnov() {
        Ui.bezpecne(okno, this::nacitajData);
    }

    @FXML
    private void pridaj() {
        okno.novyKlient();
    }
}
