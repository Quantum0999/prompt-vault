package com.promptvault;

import com.promptvault.controller.MainController;
import com.promptvault.database.DatabaseManager;
import com.promptvault.service.AgentFileService;
import com.promptvault.service.ContextService;
import com.promptvault.service.PromptService;
import com.promptvault.ui.Ui;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.sql.SQLException;

/**
 * Starts Prompt Vault: loads the fonts, opens the database, creates the services and shows the main window.
 */
public class Main extends Application {

    @Override
    public void start(Stage stage) {
        for (String font : new String[] {"inter-400.ttf", "inter-500.ttf", "jetbrains-mono-400.ttf"}) {
            try (InputStream input = Main.class.getResourceAsStream("/fonts/" + font)) {
                Font.loadFont(input, 13);
            } catch (IOException e) {
                System.err.println("Could not load font " + font + ": " + e.getMessage());
            }
        }

        // The PROMPT_VAULT_DB environment variable can point the app at another database file, for testing.
        String override = System.getenv("PROMPT_VAULT_DB");
        DatabaseManager database = override == null || override.isBlank()
                ? DatabaseManager.createDefault() : new DatabaseManager(Path.of(override));
        try {
            database.initialise();
            PromptService promptService = new PromptService(database);
            ContextService contextService = new ContextService();
            AgentFileService agentFileService = new AgentFileService(database, promptService);
            Ui ui = new Ui(database, stage);

            FXMLLoader loader = new FXMLLoader(Main.class.getResource("/fxml/main.fxml"));
            Parent root = loader.load();
            ui.style(root);
            stage.setScene(new Scene(root, 1280, 800));
            stage.setTitle("Prompt Vault");
            stage.getIcons().add(new Image(Main.class.getResourceAsStream("/icon.png")));
            stage.setMinWidth(1040);
            stage.setMinHeight(660);

            MainController mainController = loader.getController();
            mainController.setup(stage, database, promptService, contextService, agentFileService, ui);
            stage.show();
        } catch (SQLException | IOException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, e.getMessage());
            alert.setTitle("Prompt Vault");
            alert.setHeaderText("Prompt Vault could not start");
            alert.showAndWait();
            Platform.exit();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }

    /**
     * Entry point of the runnable jar (java -jar prompt-vault.jar). Java refuses to start a JavaFX app
     * from a jar whose main class extends Application, so this small class, which does not, starts it.
     */
    public static class Launcher {
        public static void main(String[] args) {
            Application.launch(Main.class, args);
        }
    }
}
