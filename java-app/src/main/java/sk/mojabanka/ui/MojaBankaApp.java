package sk.mojabanka.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import sk.mojabanka.db.Databaza;
import sk.mojabanka.model.Klient;
import sk.mojabanka.service.BankaException;
import sk.mojabanka.service.BankaService;

import java.util.function.Supplier;

/**
 * Hlavné okno JavaFX aplikácie "Moja banka". Používa rovnakú SQLite databázu a rovnaké pravidlá
 * ako Python web, takže sa dá striedavo pracovať v oboch.
 */
public class MojaBankaApp extends Application implements Okno {
    private BankaService banka;
    private Klient klient;
    private final ToolBar hlavicka = new ToolBar();
    private final VBox oznamBox = new VBox();
    private final VBox obsah = new VBox();
    private ScrollPane scroll;
    private boolean ponechatOznam;

    @Override
    public void start(Stage stage) {
        try {
            banka = new BankaService(Databaza.najdi());
        } catch (RuntimeException e) {
            Alert a = new Alert(Alert.AlertType.ERROR, e.getMessage());
            a.setHeaderText("Databázu sa nepodarilo otvoriť");
            a.showAndWait();
            Platform.exit();
            return;
        }

        VBox stranka = new VBox(10, oznamBox, obsah);
        stranka.setPadding(new Insets(12));
        oznamBox.managedProperty().bind(oznamBox.visibleProperty());
        oznamBox.visibleProperty().bind(Bindings.isNotEmpty(oznamBox.getChildren()));
        scroll = new ScrollPane(stranka);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        BorderPane root = new BorderPane(scroll);
        root.setTop(hlavicka);
        Scene scene = new Scene(root, 1000, 560);
        stage.setTitle("Moja banka");
        stage.setMinWidth(760);
        stage.setMinHeight(420);
        stage.setScene(scene);
        zostavHlavicku();
        domov();
        stage.show();
    }

    private void zostavHlavicku() {
        hlavicka.getItems().clear();
        hlavicka.setVisible(klient != null);
        hlavicka.setManaged(klient != null);
        if (klient == null) return;

        hlavicka.getItems().add(navigacia("Účty", this::domov));
        if (klient.jeOperator()) hlavicka.getItems().add(navigacia("Klienti", this::klienti));
        Region medzera = new Region();
        HBox.setHgrow(medzera, Priority.ALWAYS);
        hlavicka.getItems().addAll(medzera, new Label(klient.celeMeno()), new Separator(),
                navigacia("Odhlásiť sa", this::odhlas));
    }

    private Button navigacia(String text, Runnable akcia) {
        Button b = new Button(text);
        b.setOnAction(e -> akcia.run());
        return b;
    }

    /** Chyba pri načítaní (napr. zmazaný účet z webu) nesmie prekryť stránku prázdnym panelom. */
    private void ukaz(Supplier<Node> stranka) {
        try {
            if (klient != null) {
                Klient aktualny = banka.prihlasenyKlient(klient);
                boolean zmenaMena = !klient.celeMeno().equals(aktualny.celeMeno());
                klient = aktualny;
                if (zmenaMena) zostavHlavicku();
            }
            Node n = stranka.get();
            if (!ponechatOznam) oznamBox.getChildren().clear();
            ponechatOznam = false;
            obsah.getChildren().setAll(n);
            scroll.setVvalue(0);
        } catch (BankaException e) {
            // Pri zrušenom účte stačí obnoviť prehľad. Neplatné prihlásenie ukončíme.
            try {
                obsah.getChildren().setAll(UctyView.vytvor(this));
            } catch (BankaException neplatnePrihlasenie) {
                odhlas();
            }
            oznam(e.getMessage(), true);
        }
    }

    // ------------------------------------------------------------------ Okno

    @Override public BankaService banka() { return banka; }

    @Override public Klient klient() { return klient; }

    @Override
    public void prihlaseny(Klient k) {
        klient = k;
        oznamBox.getChildren().clear();
        zostavHlavicku();
        domov();
    }

    @Override
    public void odhlas() {
        klient = null;
        oznamBox.getChildren().clear();
        zostavHlavicku();
        domov();
    }

    @Override
    public void domov() {
        ukaz(() -> klient == null ? PrihlasenieView.vytvor(this) : UctyView.vytvor(this));
    }

    @Override public void detailUctu(String cisloUctu) { ukaz(() -> UcetView.vytvor(this, cisloUctu)); }

    @Override public void klienti() { ukaz(() -> KlientiView.vytvor(this)); }

    @Override public void detailKlienta(int id) { ukaz(() -> KlientView.vytvor(this, id)); }

    @Override public void novyKlient() { ukaz(() -> NovyKlientView.vytvor(this, null)); }

    @Override public void upravKlienta(int id) {
        ukaz(() -> NovyKlientView.vytvor(this, banka.klient(klient, id)));
    }

    @Override public void novyUcet() { ukaz(() -> NovyUcetView.vytvor(this, null)); }

    @Override public void upravUcet(String cislo) {
        ukaz(() -> NovyUcetView.vytvor(this, banka.ucet(klient, cislo)));
    }

    @Override
    public void oznam(String text, boolean chyba) {
        ponechatOznam = false;
        scroll.setVvalue(0);
        Label l = new Label(chyba ? "Chyba: " + text : text);
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        oznamBox.getChildren().setAll(l);
    }

    @Override
    public void oznamPotom(String text, boolean chyba) {
        oznam(text, chyba);
        ponechatOznam = true;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
