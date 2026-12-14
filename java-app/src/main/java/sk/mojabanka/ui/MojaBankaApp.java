package sk.mojabanka.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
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
    private final HBox hlavicka = new HBox(16);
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

        VBox stranka = new VBox(16, oznamBox, obsah);
        stranka.setMaxWidth(1040);
        stranka.setPadding(new Insets(28, 24, 40, 24));
        HBox stred = new HBox(stranka);
        stred.setAlignment(Pos.TOP_CENTER);
        HBox.setHgrow(stranka, Priority.ALWAYS);
        scroll = new ScrollPane(stred);
        scroll.setFitToWidth(true);

        BorderPane root = new BorderPane(scroll);
        root.setTop(hlavicka);
        root.getStyleClass().add("page");

        Scene scene = new Scene(root, 1120, 760);
        scene.getStylesheets().add(getClass().getResource("style.css").toExternalForm());
        stage.setTitle("Moja banka");
        stage.setMinWidth(860);
        stage.setMinHeight(560);
        stage.setScene(scene);
        zostavHlavicku();
        domov();
        stage.show();
    }

    private void zostavHlavicku() {
        hlavicka.getChildren().clear();
        hlavicka.getStyleClass().setAll("site-header");
        hlavicka.setAlignment(Pos.CENTER_LEFT);

        Label znacka = new Label("m.");
        znacka.getStyleClass().add("brand-mark");
        Label nazov = new Label("Moja banka");
        nazov.getStyleClass().add("brand");
        HBox brand = new HBox(8, znacka, nazov);
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.setOnMouseClicked(e -> domov());
        hlavicka.getChildren().add(brand);

        if (klient != null) {
            hlavicka.getChildren().add(navigacia("Účty", this::domov));
            if (klient.jeOperator()) hlavicka.getChildren().add(navigacia("Klienti", this::klienti));
            Region medzera = new Region();
            HBox.setHgrow(medzera, Priority.ALWAYS);
            Label meno = new Label(klient.celeMeno());
            meno.getStyleClass().add("user-label");
            Button odhlasit = new Button("Odhlásiť sa");
            odhlasit.getStyleClass().add("nav-link");
            odhlasit.setOnAction(e -> odhlas());
            hlavicka.getChildren().addAll(medzera, meno, odhlasit);
        }
    }

    private Button navigacia(String text, Runnable akcia) {
        Button b = new Button(text);
        b.getStyleClass().add("nav-link");
        b.setOnAction(e -> akcia.run());
        return b;
    }

    /** Chyba pri načítaní (napr. zmazaný účet z webu) nesmie prekryť stránku prázdnym panelom. */
    private void ukaz(Supplier<Node> stranka) {
        try {
            if (klient != null) {
                Klient aktualny = banka.prihlasenyKlient(klient);
                if (!klient.equals(aktualny)) {
                    klient = aktualny;
                    zostavHlavicku();
                }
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
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        l.getStyleClass().addAll("notice", chyba ? "notice-chyba" : "notice-ok");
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
