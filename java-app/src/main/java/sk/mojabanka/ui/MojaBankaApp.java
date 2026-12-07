package sk.mojabanka.ui;

import javafx.application.Application;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import sk.mojabanka.db.DatabaseManager;
import sk.mojabanka.model.*;

public class MojaBankaApp extends Application {

    private Stage primaryStage;
    private Klient prihlasenyPouzivatel;

    @Override
    public void start(Stage stage) {
        DatabaseManager.inicializujDatabazu();
        this.primaryStage = stage;
        this.primaryStage.setTitle("MojaBanka 2026 - JavaFX Desktop");
        zobrazPrihlasovaciuObrazovku();
        this.primaryStage.show();
    }

    // =========================================================================
    // 1. PRIHLASOVACI FORMULAR + VEREJNY VKLAD BEZ PRIHLASENIA
    // =========================================================================
    private void zobrazPrihlasovaciuObrazovku() {
        this.prihlasenyPouzivatel = null;

        Label nadpis = new Label("MojaBanka - Prihlásenie do systému");
        nadpis.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");

        TextField emailField = new TextField();
        emailField.setPromptText("Email (napr. operator@banka.sk)");

        PasswordField hesloField = new PasswordField();
        hesloField.setPromptText("Heslo (predvolene: admin123)");

        Button loginBtn = new Button("Prihlásiť sa");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setStyle("-fx-background-color: #1e6091; -fx-text-fill: white; -fx-font-weight: bold;");

        Label statusLabel = new Label();
        statusLabel.setStyle("-fx-text-fill: #c1121f;");

        loginBtn.setOnAction(e -> {
            Klient k = DatabaseManager.prihlasKlienta(emailField.getText(), hesloField.getText());
            if (k != null) {
                this.prihlasenyPouzivatel = k;
                if (k.jeOperator()) {
                    zobrazObrazovkuOperatora();
                } else {
                    zobrazObrazovkuMajitela();
                }
            } else {
                statusLabel.setText("Nesprávny email alebo heslo!");
            }
        });

        VBox loginBox = new VBox(10,
                new Label("Prihlasovací formulár:"),
                emailField, hesloField, loginBtn, statusLabel
        );
        loginBox.setPadding(new Insets(15));
        loginBox.setStyle("-fx-border-color: #cccccc; -fx-border-radius: 6; -fx-background-color: #f8f9fa;");

        // Sekcia pre uzivatela bez pristupovych prav k uctu (iba vklad)
        Label verejnyNadpis = new Label("Rýchly vklad na účet (bez prihlásenia)");
        verejnyNadpis.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        TextField verejnyUcetField = new TextField();
        verejnyUcetField.setPromptText("Číslo účtu (napr. SK10000000000001)");

        TextField verejnaSumaField = new TextField();
        verejnaSumaField.setPromptText("Suma vkladu v EUR");

        Button verejnyVkladBtn = new Button("Vložiť peniaze na účet");
        verejnyVkladBtn.setMaxWidth(Double.MAX_VALUE);

        verejnyVkladBtn.setOnAction(e -> {
            try {
                Ucet u = DatabaseManager.najdiUcet(verejnyUcetField.getText());
                if (u == null) {
                    ukazChybu("Účet s týmto číslom neexistuje.");
                    return;
                }
                double suma = Double.parseDouble(verejnaSumaField.getText().replace(",", "."));
                u.vklad(suma);
                // Pozor: uzivatel bez pristupovych prav nevidi zostatok uctu!
                ukazInfo("Vklad vo výške " + String.format("%.2f", suma) + " EUR na účet " + u.getCisloUctu() + " prebehol úspešne.");
                verejnyUcetField.clear();
                verejnaSumaField.clear();
            } catch (NumberFormatException ex) {
                ukazChybu("Zadajte platnú číselnú sumu.");
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        VBox verejnyBox = new VBox(10,
                verejnyNadpis,
                new Label("Používateľ bez prístupových práv môže na účet iba vložiť peniaze:"),
                verejnyUcetField, verejnaSumaField, verejnyVkladBtn
        );
        verejnyBox.setPadding(new Insets(15));
        verejnyBox.setStyle("-fx-border-color: #cccccc; -fx-border-radius: 6; -fx-background-color: #ffffff;");

        VBox root = new VBox(20, nadpis, loginBox, verejnyBox);
        root.setPadding(new Insets(25));
        root.setAlignment(Pos.TOP_CENTER);

        primaryStage.setScene(new Scene(root, 480, 520));
    }

    // =========================================================================
    // 2. OBRAZOVKA OPERATORA V BANKE
    // =========================================================================
    private void zobrazObrazovkuOperatora() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(15));

        Label header = new Label("Operátor banky: " + prihlasenyPouzivatel.getMeno() + " " + prihlasenyPouzivatel.getPriezvisko());
        header.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        Button logoutBtn = new Button("Odhlásiť sa");
        logoutBtn.setOnAction(e -> zobrazPrihlasovaciuObrazovku());

        HBox topBar = new HBox(15, header, new Region(), logoutBtn);
        HBox.setHgrow(topBar.getChildren().get(1), Priority.ALWAYS);
        topBar.setPadding(new Insets(0, 0, 15, 0));
        root.setTop(topBar);

        // --- Tabulka vsetkych uctov ---
        TableView<Ucet> tabulkaUctov = vytvorTabulkuUctov();
        Runnable obnovTabulky = () -> tabulkaUctov.setItems(FXCollections.observableArrayList(DatabaseManager.nacitajVsetkyUcty()));
        obnovTabulky.run();

        // --- Tabulka klientov (BEZ HESLA podla zadania!) ---
        TableView<Klient> tabulkaKlientov = new TableView<>();
        TableColumn<Klient, Number> colId = new TableColumn<>("ID");
        colId.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getId()));
        TableColumn<Klient, String> colMeno = new TableColumn<>("Meno");
        colMeno.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMeno()));
        TableColumn<Klient, String> colPriezvisko = new TableColumn<>("Priezvisko");
        colPriezvisko.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPriezvisko()));
        TableColumn<Klient, String> colEmail = new TableColumn<>("Email");
        colEmail.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEmail()));
        TableColumn<Klient, String> colPrava = new TableColumn<>("Prístupové práva");
        colPrava.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPristupovePrava().getNazov()));
        tabulkaKlientov.getColumns().addAll(colId, colMeno, colPriezvisko, colEmail, colPrava);
        tabulkaKlientov.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        Runnable obnovVsetko = () -> {
            obnovTabulky.run();
            tabulkaKlientov.setItems(FXCollections.observableArrayList(DatabaseManager.nacitajVsetkychKlientov()));
        };
        obnovVsetko.run();

        // --- Registracny formular A: Klient ---
        TextField menoF = new TextField(); menoF.setPromptText("Meno");
        TextField priezviskoF = new TextField(); priezviskoF.setPromptText("Priezvisko");
        TextField emailF = new TextField(); emailF.setPromptText("Email (login)");
        PasswordField hesloF = new PasswordField(); hesloF.setPromptText("Heslo");
        ComboBox<Rola> rolaBox = new ComboBox<>(FXCollections.observableArrayList(Rola.values()));
        rolaBox.setValue(Rola.MAJITEL);

        Button pridajKlientaBtn = new Button("Registrovať klienta (Formulár A)");
        pridajKlientaBtn.setMaxWidth(Double.MAX_VALUE);
        pridajKlientaBtn.setOnAction(e -> {
            try {
                if (menoF.getText().isBlank() || priezviskoF.getText().isBlank() || emailF.getText().isBlank() || hesloF.getText().isBlank()) {
                    ukazChybu("Vyplňte všetky údaje klienta.");
                    return;
                }
                Klient novy = new Klient(menoF.getText(), priezviskoF.getText(), emailF.getText(), hesloF.getText(), rolaBox.getValue());
                DatabaseManager.pridajKlienta(novy);
                menoF.clear(); priezviskoF.clear(); emailF.clear(); hesloF.clear();
                obnovVsetko.run();
                ukazInfo("Klient bol úspešne zaevidovaný do databázy (ID: " + novy.getId() + ").");
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        VBox formA = new VBox(8,
                new Label("Registračný formulár A - Nový klient"),
                menoF, priezviskoF, emailF, hesloF, rolaBox, pridajKlientaBtn
        );
        formA.setPadding(new Insets(10));
        formA.setStyle("-fx-border-color: #d0d7de; -fx-border-radius: 5;");

        // --- Registracny formular B: Ucet ---
        ComboBox<String> typUctuBox = new ComboBox<>(FXCollections.observableArrayList("Bežný účet", "Účet do mínusu"));
        typUctuBox.setValue("Bežný účet");
        TextField cisloUctuF = new TextField(); cisloUctuF.setPromptText("Číslo účtu (napr. SK123456)");
        TextField idMajitelaF = new TextField(); idMajitelaF.setPromptText("ID majiteľa (z tabuľky klientov)");
        TextField zostatokF = new TextField(); zostatokF.setPromptText("Počiatočný zostatok (EUR)");
        TextField urokF = new TextField(); urokF.setPromptText("Úrok (%)");
        TextField limitF = new TextField(); limitF.setPromptText("Limit prečerpania (EUR)");
        TextField urokMinusF = new TextField(); urokMinusF.setPromptText("Úrok v mínuse (%)");
        limitF.setDisable(true);
        urokMinusF.setDisable(true);

        typUctuBox.setOnAction(e -> {
            boolean jeMinus = "Účet do mínusu".equals(typUctuBox.getValue());
            limitF.setDisable(!jeMinus);
            urokMinusF.setDisable(!jeMinus);
        });

        Button vytvorUcetBtn = new Button("Vytvoriť účet (Formulár B)");
        vytvorUcetBtn.setMaxWidth(Double.MAX_VALUE);
        vytvorUcetBtn.setOnAction(e -> {
            try {
                String cislo = cisloUctuF.getText();
                int idMaj = Integer.parseInt(idMajitelaF.getText().trim());
                double zost = Double.parseDouble(zostatokF.getText().replace(",", "."));
                double urok = Double.parseDouble(urokF.getText().replace(",", "."));

                Ucet novyUcet;
                if ("Účet do mínusu".equals(typUctuBox.getValue())) {
                    double limit = Double.parseDouble(limitF.getText().replace(",", "."));
                    double urokMin = Double.parseDouble(urokMinusF.getText().replace(",", "."));
                    novyUcet = new UcetDoMinusu(cislo, idMaj, zost, urok, limit, urokMin);
                } else {
                    novyUcet = new Ucet(cislo, idMaj, zost, urok);
                }

                Ucet.vytvorUcet(novyUcet, prihlasenyPouzivatel);
                cisloUctuF.clear(); idMajitelaF.clear(); zostatokF.clear(); urokF.clear(); limitF.clear(); urokMinusF.clear();
                obnovVsetko.run();
                ukazInfo("Účet bol úspešne vytvorený.");
            } catch (NumberFormatException ex) {
                ukazChybu("Skontrolujte číselné polia (ID majiteľa, zostatok, úroky, limit).");
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        VBox formB = new VBox(8,
                new Label("Registračný formulár B - Nový účet"),
                typUctuBox, cisloUctuF, idMajitelaF, zostatokF, urokF, limitF, urokMinusF, vytvorUcetBtn
        );
        formB.setPadding(new Insets(10));
        formB.setStyle("-fx-border-color: #d0d7de; -fx-border-radius: 5;");

        // --- Operacie operatora s vybranym uctom ---
        TextField vkladOpField = new TextField();
        vkladOpField.setPromptText("Suma vkladu (EUR)");
        Button vkladOpBtn = new Button("Vložiť na vybraný účet");
        Button urokOpBtn = new Button("Zarátať úrok vybranému účtu");
        Button urokVsetkymBtn = new Button("Zarátať úrok VŠETKÝM účtom");
        Button zrusUcetBtn = new Button("Zrušiť vybraný účet");
        zrusUcetBtn.setStyle("-fx-background-color: #d62828; -fx-text-fill: white;");

        vkladOpBtn.setOnAction(e -> {
            Ucet vybrany = tabulkaUctov.getSelectionModel().getSelectedItem();
            if (vybrany == null) { ukazChybu("Najprv vyberte účet v tabuľke."); return; }
            try {
                double suma = Double.parseDouble(vkladOpField.getText().replace(",", "."));
                vybrany.vklad(suma);
                vkladOpField.clear();
                obnovVsetko.run();
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        urokOpBtn.setOnAction(e -> {
            Ucet vybrany = tabulkaUctov.getSelectionModel().getSelectedItem();
            if (vybrany == null) { ukazChybu("Najprv vyberte účet v tabuľke."); return; }
            vybrany.zapocitajUrok();
            obnovVsetko.run();
            ukazInfo("Úrok bol započítaný pre účet " + vybrany.getCisloUctu());
        });

        urokVsetkymBtn.setOnAction(e -> {
            for (Ucet u : DatabaseManager.nacitajVsetkyUcty()) {
                u.zapocitajUrok();
            }
            obnovVsetko.run();
            ukazInfo("Úroky boli započítané pre všetky účty v banke.");
        });

        zrusUcetBtn.setOnAction(e -> {
            Ucet vybrany = tabulkaUctov.getSelectionModel().getSelectedItem();
            if (vybrany == null) { ukazChybu("Najprv vyberte účet v tabuľke."); return; }
            try {
                Ucet.zrusUcet(vybrany.getCisloUctu(), prihlasenyPouzivatel);
                obnovVsetko.run();
                ukazInfo("Účet " + vybrany.getCisloUctu() + " bol zrušený.");
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        HBox akcieUctuBar = new HBox(10, vkladOpField, vkladOpBtn, urokOpBtn, urokVsetkymBtn, zrusUcetBtn);
        akcieUctuBar.setPadding(new Insets(10, 0, 10, 0));

        VBox lavyPanel = new VBox(12, formA, formB);
        lavyPanel.setPrefWidth(290);
        ScrollPane lavyScroll = new ScrollPane(lavyPanel);
        lavyScroll.setFitToWidth(true);

        VBox pravyPanel = new VBox(10,
                new Label("Všetky účty v banke (operátor vidí zostatky a môže vkladať / úrokovať, nie vyberať):"),
                tabulkaUctov,
                akcieUctuBar,
                new Label("Zoznam klientov (heslá sú skryté):"),
                tabulkaKlientov
        );
        VBox.setVgrow(tabulkaUctov, Priority.ALWAYS);
        VBox.setVgrow(tabulkaKlientov, Priority.ALWAYS);

        root.setLeft(lavyScroll);
        BorderPane.setMargin(lavyScroll, new Insets(0, 15, 0, 0));
        root.setCenter(pravyPanel);

        primaryStage.setScene(new Scene(root, 1120, 720));
    }

    // =========================================================================
    // 3. OBRAZOVKA MAJITELA UCTU
    // =========================================================================
    private void zobrazObrazovkuMajitela() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(15));

        Label header = new Label("Vitajte, " + prihlasenyPouzivatel.getMeno() + " " + prihlasenyPouzivatel.getPriezvisko() +
                " (ID: " + prihlasenyPouzivatel.getId() + ")");
        header.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        Button logoutBtn = new Button("Odhlásiť sa");
        logoutBtn.setOnAction(e -> zobrazPrihlasovaciuObrazovku());

        HBox topBar = new HBox(15, header, new Region(), logoutBtn);
        HBox.setHgrow(topBar.getChildren().get(1), Priority.ALWAYS);
        topBar.setPadding(new Insets(0, 0, 15, 0));
        root.setTop(topBar);

        TableView<Ucet> mojeUctyTabulka = vytvorTabulkuUctov();
        Runnable obnovMojeUcty = () -> mojeUctyTabulka.setItems(
                FXCollections.observableArrayList(DatabaseManager.nacitajUctyMajitela(prihlasenyPouzivatel.getId()))
        );
        obnovMojeUcty.run();

        TextField sumaField = new TextField();
        sumaField.setPromptText("Suma v EUR");

        Button vkladBtn = new Button("Vložiť na vybraný účet");
        vkladBtn.setStyle("-fx-background-color: #2b9348; -fx-text-fill: white;");

        Button vyberBtn = new Button("Vybrať z vybraného účtu");
        vyberBtn.setStyle("-fx-background-color: #1e6091; -fx-text-fill: white;");

        Button detailBtn = new Button("Detail účtu");

        vkladBtn.setOnAction(e -> {
            Ucet vybrany = mojeUctyTabulka.getSelectionModel().getSelectedItem();
            if (vybrany == null) { ukazChybu("Vyberte si svoj účet v tabuľke."); return; }
            try {
                double suma = Double.parseDouble(sumaField.getText().replace(",", "."));
                vybrany.vklad(suma);
                sumaField.clear();
                obnovMojeUcty.run();
            } catch (NumberFormatException ex) {
                ukazChybu("Zadajte platnú sumu.");
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        vyberBtn.setOnAction(e -> {
            Ucet vybrany = mojeUctyTabulka.getSelectionModel().getSelectedItem();
            if (vybrany == null) { ukazChybu("Vyberte si svoj účet v tabuľke."); return; }
            try {
                double suma = Double.parseDouble(sumaField.getText().replace(",", "."));
                vybrany.vyber(suma, prihlasenyPouzivatel);
                sumaField.clear();
                obnovMojeUcty.run();
            } catch (NumberFormatException ex) {
                ukazChybu("Zadajte platnú sumu.");
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        detailBtn.setOnAction(e -> {
            Ucet vybrany = mojeUctyTabulka.getSelectionModel().getSelectedItem();
            if (vybrany == null) { ukazChybu("Vyberte si účet v tabuľke."); return; }
            try {
                ukazInfo(vybrany.zistiInformacie(prihlasenyPouzivatel));
            } catch (Exception ex) {
                ukazChybu(ex.getMessage());
            }
        });

        HBox ovladanieBar = new HBox(10, sumaField, vkladBtn, vyberBtn, detailBtn);
        ovladanieBar.setPadding(new Insets(12, 0, 0, 0));

        VBox centerBox = new VBox(10,
                new Label("Vaše bankové účty (môžete prezerať, vkladať a vyberať):"),
                mojeUctyTabulka,
                ovladanieBar
        );
        VBox.setVgrow(mojeUctyTabulka, Priority.ALWAYS);
        root.setCenter(centerBox);

        primaryStage.setScene(new Scene(root, 880, 480));
    }

    private TableView<Ucet> vytvorTabulkuUctov() {
        TableView<Ucet> table = new TableView<>();

        TableColumn<Ucet, String> colCislo = new TableColumn<>("Číslo účtu");
        colCislo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCisloUctu()));

        TableColumn<Ucet, String> colTyp = new TableColumn<>("Typ účtu");
        colTyp.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue() instanceof UcetDoMinusu ? "Účet do mínusu" : "Bežný účet"
        ));

        TableColumn<Ucet, Number> colMajitel = new TableColumn<>("ID majiteľa");
        colMajitel.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getIdMajitela()));

        TableColumn<Ucet, Number> colZostatok = new TableColumn<>("Zostatok (EUR)");
        colZostatok.setCellValueFactory(c -> new SimpleDoubleProperty(
                Math.round(c.getValue().getZostatok() * 100.0) / 100.0
        ));

        TableColumn<Ucet, Number> colUrok = new TableColumn<>("Úrok (%)");
        colUrok.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getUrok()));

        TableColumn<Ucet, Number> colLimit = new TableColumn<>("Limit prečerpania");
        colLimit.setCellValueFactory(c -> new SimpleDoubleProperty(
                c.getValue() instanceof UcetDoMinusu udm ? udm.getLimitPrecerpania() : 0.0
        ));

        TableColumn<Ucet, Number> colUrokMinus = new TableColumn<>("Úrok v mínuse (%)");
        colUrokMinus.setCellValueFactory(c -> new SimpleDoubleProperty(
                c.getValue() instanceof UcetDoMinusu udm ? udm.getUrokVMinuse() : 0.0
        ));

        table.getColumns().addAll(colCislo, colTyp, colMajitel, colZostatok, colUrok, colLimit, colUrokMinus);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        return table;
    }

    private void ukazChybu(String sprava) {
        Alert alert = new Alert(Alert.AlertType.ERROR, sprava, ButtonType.OK);
        alert.setHeaderText("Chyba operácie");
        alert.showAndWait();
    }

    private void ukazInfo(String sprava) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, sprava, ButtonType.OK);
        alert.setHeaderText("Informácia");
        alert.showAndWait();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
