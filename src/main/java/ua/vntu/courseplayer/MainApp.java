package ua.vntu.courseplayer;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ua.vntu.courseplayer.ui.PlayerView;

public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        PlayerView root = new PlayerView();
        stage.setTitle("Універсальний медіаплеєр");
        stage.setScene(new Scene(root, 1180, 680));
        stage.setMinWidth(900);
        stage.setMinHeight(560);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
