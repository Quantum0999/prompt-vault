package com.promptvault.controller;

import com.promptvault.ui.Ui;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;

import java.io.File;
import java.sql.SQLException;

/**
 * Settings: the theme, the optional example prompts, and where the data is stored.
 */
public class SettingsController {

    @FXML private ToggleGroup themeGroup;
    @FXML private ToggleButton settingsLight;
    @FXML private ToggleButton settingsDark;
    @FXML private Label examplesDescription;
    @FXML private Button examplesButton;
    @FXML private TextField databasePathField;
    @FXML private Button copyPathButton;
    @FXML private Label storageLabel;
    @FXML private Label aboutLabel;

    private MainController main;
    private boolean hasExamples;

    @FXML
    private void initialize() {
        Ui.decorate(settingsLight, "sun", 13, null);
        Ui.decorate(settingsDark, "moon", 13, null);
        Ui.decorate(copyPathButton, "copy", 13, null);
        MainController.keepOneSelected(themeGroup);
        aboutLabel.setText("A local prompt library and context builder for AI coding assistants. "
                + "Running on Java " + System.getProperty("java.version")
                + " and JavaFX " + System.getProperty("javafx.version") + ".");
    }

    public void setup(MainController main) {
        this.main = main;
        databasePathField.setText(main.getDatabase().getDatabasePath().toAbsolutePath().toString());
        updateThemeButtons();
    }

    public void refresh() {
        updateThemeButtons();
        try {
            hasExamples = main.getPromptService().hasExamplePrompts();
            long size = new File(databasePathField.getText()).length();   // 0 if the file does not exist yet
            storageLabel.setText(Ui.plural(main.getPromptService().countPrompts(), "prompt") + " and "
                    + Ui.plural(main.getPromptService().countAllVersions(), "saved version")
                    + " in a " + Ui.fileSize(size) + " database.");
        } catch (SQLException e) {
            main.getUi().error("Could not read the database", e.getMessage());
        }

        examplesButton.getStyleClass().remove("secondary-danger");
        if (hasExamples) {
            examplesDescription.setText("Example prompts are in your library, tagged “example”. "
                    + "Removing them does not affect your own prompts.");
            examplesButton.setText("Remove examples");
            examplesButton.getStyleClass().add("secondary-danger");
        } else {
            examplesDescription.setText("Add four sample prompts for refactoring, testing, onboarding and debugging. "
                    + "They are labelled as examples and can be removed here.");
            examplesButton.setText("Add examples");
        }
    }

    public void updateThemeButtons() {
        (main.getUi().isDark() ? settingsDark : settingsLight).setSelected(true);
    }

    @FXML
    private void useLight() {
        main.setTheme(false);
    }

    @FXML
    private void useDark() {
        main.setTheme(true);
    }

    @FXML
    private void toggleExamples() {
        try {
            if (hasExamples) {
                if (!main.getUi().confirm("Remove example prompts?", "All prompts marked as examples, and their "
                        + "saved versions, will be deleted. Your own prompts are not affected.", "Remove examples", true)) {
                    return;
                }
                int removed = main.getPromptService().removeExamplePrompts();
                main.showStatus("Removed " + Ui.plural(removed, "example prompt"));
            } else {
                main.getPromptService().addExamplePrompts();
                main.showStatus("Added 4 example prompts");
            }
            refresh();
            main.refreshSidebar();
        } catch (SQLException e) {
            main.getUi().error("Could not update the example prompts", e.getMessage());
        }
    }

    @FXML
    private void copyPath() {
        main.copyToClipboard(databasePathField.getText(), "Database path copied");
    }
}
