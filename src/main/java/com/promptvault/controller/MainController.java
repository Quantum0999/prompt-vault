package com.promptvault.controller;

import com.promptvault.database.DatabaseManager;
import com.promptvault.service.AgentFileService;
import com.promptvault.service.ContextService;
import com.promptvault.service.PromptService;
import com.promptvault.ui.Ui;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

/**
 * Controls the main window: the sidebar (sections, counts and categories), switching between
 * sections, the theme button, keyboard shortcuts and the short confirmation messages ("Prompt saved").
 * It also gives the section controllers access to the services.
 */
public class MainController {

    @FXML private StackPane contentArea;
    @FXML private StackPane brandMark;
    @FXML private ToggleGroup navGroup;
    @FXML private ToggleButton navOverview;
    @FXML private ToggleButton navLibrary;
    @FXML private ToggleButton navHistory;
    @FXML private ToggleButton navContext;
    @FXML private ToggleButton navAgents;
    @FXML private ToggleButton navSettings;
    @FXML private VBox categoryList;
    @FXML private Button themeButton;
    @FXML private HBox statusMessageBox;
    @FXML private StackPane statusIcon;
    @FXML private Label statusMessage;

    private Label libraryCount;
    private Label historyCount;
    private Label agentsCount;

    private Stage stage;
    private DatabaseManager database;
    private PromptService promptService;
    private ContextService contextService;
    private AgentFileService agentFileService;
    private Ui ui;

    private Parent overviewView;
    private Parent libraryView;
    private Parent historyView;
    private Parent contextView;
    private Parent agentsView;
    private Parent settingsView;

    private DashboardController dashboardController;
    private PromptController promptController;
    private VersionController versionController;
    private ContextController contextController;
    private AgentController agentController;
    private SettingsController settingsController;

    private SequentialTransition statusAnimation;

    @FXML
    private void initialize() {
        ImageView logo = new ImageView(new Image(MainController.class.getResourceAsStream("/icon.png")));
        logo.setFitWidth(26);
        logo.setFitHeight(26);
        logo.setSmooth(true);
        brandMark.getChildren().add(logo);
        statusIcon.getChildren().add(Ui.icon("check", 12));
        StackPane.setMargin(statusMessageBox, new Insets(0, 0, 24, 0));

        createRowContent(navOverview, Ui.icon("overview", 15), "Overview");
        libraryCount = createRowContent(navLibrary, Ui.icon("library", 15), "Library");
        historyCount = createRowContent(navHistory, Ui.icon("history", 15), "History");
        createRowContent(navContext, Ui.icon("context", 15), "Context Builder");
        agentsCount = createRowContent(navAgents, Ui.icon("agents", 15), "Agent Files");
        createRowContent(navSettings, Ui.icon("settings", 15), "Settings");
        keepOneSelected(navGroup);
    }

    /** Stops a group of toggle buttons from ending up with none selected when the selected one is clicked again. */
    static void keepOneSelected(ToggleGroup group) {
        group.selectedToggleProperty().addListener((observable, oldToggle, newToggle) -> {
            if (newToggle == null && oldToggle != null) {
                oldToggle.setSelected(true);
            }
        });
    }

    /** Gives a sidebar row an icon, a label and a count on the right. Returns the count label. */
    private Label createRowContent(ButtonBase button, Node icon, String title) {
        Label count = Ui.label("", "nav-count");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(9, icon, Ui.label(title, "nav-label"), spacer, count);
        row.setAlignment(Pos.CENTER_LEFT);
        row.prefWidthProperty().bind(button.widthProperty().subtract(16));   // so the count lines up on the right
        button.setGraphic(row);
        button.setText(null);
        return count;
    }

    /** Called by Main once the window exists. Loads every section now, so switching between them is instant. */
    public void setup(Stage stage, DatabaseManager database, PromptService promptService,
                      ContextService contextService, AgentFileService agentFileService, Ui ui) throws IOException {
        this.stage = stage;
        this.database = database;
        this.promptService = promptService;
        this.contextService = contextService;
        this.agentFileService = agentFileService;
        this.ui = ui;

        FXMLLoader loader = load("dashboard.fxml");
        overviewView = loader.getRoot();
        dashboardController = loader.getController();
        loader = load("library.fxml");
        libraryView = loader.getRoot();
        promptController = loader.getController();
        loader = load("history.fxml");
        historyView = loader.getRoot();
        versionController = loader.getController();
        loader = load("context.fxml");
        contextView = loader.getRoot();
        contextController = loader.getController();
        loader = load("agents.fxml");
        agentsView = loader.getRoot();
        agentController = loader.getController();
        loader = load("settings.fxml");
        settingsView = loader.getRoot();
        settingsController = loader.getController();

        dashboardController.setup(this);
        promptController.setup(this);
        versionController.setup(this);
        contextController.setup(this);
        agentController.setup(this);
        settingsController.setup(this);

        updateThemeButton();
        registerShortcuts();
        stage.setOnCloseRequest(event -> {
            if (!promptController.confirmDiscardChanges()) {
                event.consume();
            }
        });
        showOverview();
    }

    private FXMLLoader load(String fileName) throws IOException {
        FXMLLoader loader = new FXMLLoader(MainController.class.getResource("/fxml/" + fileName));
        loader.load();
        return loader;
    }

    // ----- Navigation ---------------------------------------------------------------------

    @FXML public void showOverview() { show(overviewView, navOverview, dashboardController::refresh); }
    @FXML public void showLibrary() { show(libraryView, navLibrary, promptController::refresh); }
    @FXML public void showHistory() { show(historyView, navHistory, versionController::refresh); }
    @FXML public void showContext() { show(contextView, navContext, contextController::refresh); }
    @FXML public void showAgents() { show(agentsView, navAgents, agentController::refresh); }
    @FXML public void showSettings() { show(settingsView, navSettings, settingsController::refresh); }

    /** Reloads a section's data, highlights it in the sidebar and fades it in if it was not showing. */
    private void show(Parent view, ToggleButton button, Runnable refresh) {
        refresh.run();
        button.setSelected(true);
        refreshSidebar();
        if (!contentArea.getChildren().contains(view)) {
            contentArea.getChildren().setAll(view);
            view.setOpacity(0);
            FadeTransition fade = new FadeTransition(Duration.millis(120), view);
            fade.setToValue(1);
            fade.play();
        }
    }

    /** Opens the library with the given prompt selected. */
    public void openPrompt(int promptId) {
        showLibrary();
        promptController.selectPrompt(promptId);
    }

    public void createNewPrompt() {
        showLibrary();
        promptController.startNewPrompt();
    }

    public void openHistory(int promptId) {
        showHistory();
        versionController.selectPrompt(promptId);
    }

    /** Updates the counts next to Library, History and Agent Files, and the list of categories. */
    public void refreshSidebar() {
        try {
            int prompts = promptService.countPrompts();
            int versions = promptService.countAllVersions();
            int installs = agentFileService.getInstalls().size();
            libraryCount.setText(prompts == 0 ? "" : String.valueOf(prompts));
            historyCount.setText(versions == 0 ? "" : String.valueOf(versions));
            agentsCount.setText(installs == 0 ? "" : String.valueOf(installs));
            buildCategoryList(promptService.countFavourites(), promptService.getCategoryCounts());
            promptService.rebuildVocabulary(promptService.getAllPrompts());
        } catch (SQLException e) {
            System.err.println("Could not refresh the sidebar: " + e.getMessage());
        }
    }

    private void buildCategoryList(int starred, Map<String, Integer> categories) {
        categoryList.getChildren().clear();
        if (categories.isEmpty()) {
            Label empty = Ui.label("Categories appear here once you save a prompt.", "sidebar-empty");
            empty.setWrapText(true);
            categoryList.getChildren().add(empty);
            return;
        }
        if (starred > 0) {
            categoryList.getChildren().add(createFilterRow(Ui.icon("star", 15), "Starred", starred, null, true));
        }
        for (Map.Entry<String, Integer> entry : categories.entrySet()) {
            Region circle = new Region();
            circle.getStyleClass().add("category-dot");
            StackPane dot = new StackPane(circle);
            dot.setMinSize(15, 15);
            categoryList.getChildren().add(createFilterRow(dot, entry.getKey(), entry.getValue(), entry.getKey(), false));
        }
    }

    /** A sidebar link that opens the library filtered to one category, or to starred prompts. */
    private Button createFilterRow(Node icon, String title, int count, String category, boolean starredOnly) {
        Button row = new Button();
        row.getStyleClass().add("sidebar-link");
        row.setMaxWidth(Double.MAX_VALUE);
        createRowContent(row, icon, title).setText(String.valueOf(count));
        row.setOnAction(event -> {
            showLibrary();
            promptController.applyFilter(category, starredOnly);
        });
        return row;
    }

    // ----- Theme ----------------------------------------------------------------------------

    @FXML
    private void toggleTheme() {
        setTheme(!ui.isDark());
    }

    /** Changes the theme and keeps the sidebar button and the switch in Settings in step. */
    public void setTheme(boolean dark) {
        ui.setDark(dark);
        updateThemeButton();
        settingsController.updateThemeButtons();
    }

    private void updateThemeButton() {
        Ui.decorate(themeButton, ui.isDark() ? "sun" : "moon", 15,
                ui.isDark() ? "Switch to light theme" : "Switch to dark theme");
    }

    // ----- Shortcuts and messages -----------------------------------------------------------

    /** Cmd (Mac) or Ctrl (Windows, Linux) + 1-5 switch sections; + N, S and F create, save and search. */
    private void registerShortcuts() {
        Map<KeyCombination, Runnable> shortcuts = stage.getScene().getAccelerators();
        shortcuts.put(shortcut(KeyCode.DIGIT1), this::showOverview);
        shortcuts.put(shortcut(KeyCode.DIGIT2), this::showLibrary);
        shortcuts.put(shortcut(KeyCode.DIGIT3), this::showHistory);
        shortcuts.put(shortcut(KeyCode.DIGIT4), this::showContext);
        shortcuts.put(shortcut(KeyCode.DIGIT5), this::showAgents);
        shortcuts.put(shortcut(KeyCode.N), this::createNewPrompt);
        shortcuts.put(shortcut(KeyCode.S), () -> {
            if (contentArea.getChildren().contains(libraryView)) {
                promptController.savePrompt();
            }
        });
        shortcuts.put(shortcut(KeyCode.F), () -> {
            if (contentArea.getChildren().contains(historyView)) {
                versionController.focusSearch();   // History has its own search box
            } else {
                showLibrary();
                promptController.focusSearch();
            }
        });
    }

    private KeyCombination shortcut(KeyCode key) {
        return new KeyCodeCombination(key, KeyCombination.SHORTCUT_DOWN);
    }

    /** Shows a short confirmation at the bottom of the window that fades away after a few seconds. */
    public void showStatus(String message) {
        if (statusAnimation != null) {
            statusAnimation.stop();
        }
        statusMessage.setText(message);
        statusMessageBox.setOpacity(0);
        statusMessageBox.setVisible(true);
        FadeTransition fadeIn = new FadeTransition(Duration.millis(120), statusMessageBox);
        fadeIn.setToValue(1);
        FadeTransition fadeOut = new FadeTransition(Duration.millis(400), statusMessageBox);
        fadeOut.setToValue(0);
        statusAnimation = new SequentialTransition(fadeIn, new PauseTransition(Duration.seconds(4)), fadeOut);
        statusAnimation.setOnFinished(event -> statusMessageBox.setVisible(false));
        statusAnimation.play();
    }

    /** Puts plain text on the system clipboard and shows a short confirmation. */
    public void copyToClipboard(String text, String message) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
        showStatus(message);
    }

    // ----- Shared objects for the section controllers ---------------------------------------

    public Stage getStage() { return stage; }
    public DatabaseManager getDatabase() { return database; }
    public PromptService getPromptService() { return promptService; }
    public ContextService getContextService() { return contextService; }
    public AgentFileService getAgentFileService() { return agentFileService; }
    public Ui getUi() { return ui; }
}
