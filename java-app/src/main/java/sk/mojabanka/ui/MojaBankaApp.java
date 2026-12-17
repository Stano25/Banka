package sk.mojabanka.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import sk.mojabanka.db.Databaza;
import sk.mojabanka.service.BankaService;

import java.io.IOException;

public class MojaBankaApp extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("hlavne-okno.fxml"));
        Scene scene = new Scene(loader.load());
        HlavneOknoController okno = loader.getController();
        try {
            okno.spusti(new BankaService(Databaza.najdi()));
        } catch (RuntimeException e) {
            Alert chyba = new Alert(Alert.AlertType.ERROR, e.getMessage());
            chyba.setHeaderText("Aplikáciu sa nepodarilo spustiť");
            chyba.showAndWait();
            javafx.application.Platform.exit();
            return;
        }
        stage.setTitle("Moja banka");
        stage.setMinWidth(760);
        stage.setMinHeight(420);
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
