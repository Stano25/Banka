package sk.banka;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) {
        StackPane root = new StackPane(new Label("hello word"));
        stage.setTitle("Banka");
        stage.setScene(new Scene(root, 320, 180));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
