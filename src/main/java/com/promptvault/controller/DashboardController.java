package com.promptvault.controller;

import com.promptvault.model.Prompt;
import com.promptvault.ui.Ui;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * The Overview screen: quick actions, recently edited prompts and starred prompts.
 */
public class DashboardController {

    private static final int ROW_LIMIT = 8;

    @FXML private Label summaryLabel;
    @FXML private Button newPromptButton;
    @FXML private VBox actionList;
    @FXML private VBox recentTable;
    @FXML private VBox starredSection;
    @FXML private Label starredCount;
    @FXML private VBox starredTable;

    private MainController main;
    private final String shortcutKey = System.getProperty("os.name").toLowerCase().contains("mac") ? "⌘" : "Ctrl+";

    @FXML
    private void initialize() {
        Ui.decorate(newPromptButton, "plus", 13, null);
    }

    public void setup(MainController main) {
        this.main = main;
    }

    /** Reloads everything from the database. Called each time the Overview is shown. */
    public void refresh() {
        try {
            int promptCount = main.getPromptService().countPrompts();
            summaryLabel.setText(promptCount == 0 ? "" : Ui.plural(promptCount, "prompt"));

            actionList.getChildren().setAll(
                    createAction("plus", "New prompt", "Write an instruction you want to reuse", "N",
                            main::createNewPrompt),
                    createAction("context", "Build a context file",
                            "Bundle project files with your instructions as Markdown", "4", main::showContext),
                    createAction("agents", "Sync agent files",
                            "Install prompts into CLAUDE.md, .cursorrules or AGENTS.md", "5", main::showAgents),
                    createAction("history", "Review history", "Compare and restore earlier versions of a prompt", "3",
                            main::showHistory));
            if (promptCount == 0) {
                actionList.getChildren().add(createAction("library", "Add example prompts",
                        "Four labelled samples you can remove later in Settings", null, this::addExamples));
            }
            markLastRow(actionList);

            Map<Integer, Integer> versionCounts = main.getPromptService().countVersionsByPrompt();
            fillTable(recentTable, main.getPromptService().getRecentPrompts(ROW_LIMIT), versionCounts);
            List<Prompt> starred = main.getPromptService().getFavourites(ROW_LIMIT);
            Ui.show(starredSection, !starred.isEmpty());
            starredCount.setText(String.valueOf(main.getPromptService().countFavourites()));
            fillTable(starredTable, starred, versionCounts);
        } catch (SQLException e) {
            main.getUi().error("Could not load the overview", e.getMessage());
        }
    }

    /** One clickable quick-action row: icon, title, description and its keyboard shortcut. */
    private HBox createAction(String icon, String title, String description, String key, Runnable action) {
        Label titleLabel = Ui.label(title, "action-title");
        titleLabel.setMinWidth(Label.USE_PREF_SIZE);
        Label descriptionLabel = Ui.label(description, "action-text");
        descriptionLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(descriptionLabel, Priority.ALWAYS);

        HBox row = new HBox(Ui.icon(icon, 15), titleLabel, descriptionLabel);
        row.getStyleClass().add("action-row");
        if (key != null) {
            row.getChildren().add(Ui.label(shortcutKey + key, "kbd"));
        }
        row.setOnMouseClicked(event -> action.run());
        return row;
    }

    private void markLastRow(VBox box) {
        box.getChildren().get(box.getChildren().size() - 1).getStyleClass().add("last-row");
    }

    /** A small table: a header row, then one clickable row per prompt. */
    private void fillTable(VBox table, List<Prompt> prompts, Map<Integer, Integer> versionCounts) {
        table.getChildren().clear();
        if (prompts.isEmpty()) {
            Label empty = Ui.label("No prompts yet. Create one with New prompt, or add the examples above.", "row-empty");
            empty.setWrapText(true);
            table.getChildren().add(empty);
            return;
        }
        HBox header = new HBox(column(new Label("Title"), 0), column(new Label("Category"), 150),
                column(new Label("Versions"), 70), column(new Label("Updated"), 110), column(new Label(""), 28));
        header.getStyleClass().add("table-header");
        table.getChildren().add(header);
        for (Prompt prompt : prompts) {
            table.getChildren().add(createRow(prompt, versionCounts.getOrDefault(prompt.getId(), 0)));
        }
        markLastRow(table);
    }

    /** A row that opens the prompt when clicked, with a button to copy it straight away. */
    private HBox createRow(Prompt prompt, int versions) {
        HBox titleCell = new HBox(6, Ui.label(prompt.getTitle(), "table-cell-title"));
        titleCell.setAlignment(Pos.CENTER_LEFT);
        if (prompt.isFavourite()) {
            Node star = Ui.icon("star", 12);
            star.getStyleClass().add("star-filled");
            titleCell.getChildren().add(star);
        }
        Button copy = new Button();
        copy.getStyleClass().add("icon-button");
        Ui.decorate(copy, "copy", 14, "Copy prompt");
        copy.setOnAction(event -> main.copyToClipboard(prompt.getContent(), "Copied “" + prompt.getTitle() + "”"));

        HBox row = new HBox(column(titleCell, 0),
                column(Ui.label(prompt.getCategory(), "table-cell"), 150),
                column(Ui.label(versions == 0 ? "–" : String.valueOf(versions), "table-cell"), 70),
                column(Ui.label(Ui.relative(prompt.getUpdatedAt()), "table-cell"), 110),
                copy);
        row.getStyleClass().add("table-row");
        row.setOnMouseClicked(event -> main.openPrompt(prompt.getId()));
        return row;
    }

    /** Gives a table cell a fixed width, or (width 0) lets it take all the space that is left. */
    private Node column(Region cell, double width) {
        if (width == 0) {
            cell.setMinWidth(0);
            cell.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(cell, Priority.ALWAYS);
        } else {
            cell.setMinWidth(width);
            cell.setPrefWidth(width);
        }
        return cell;
    }

    @FXML
    private void createPrompt() {
        main.createNewPrompt();
    }

    @FXML
    private void openLibrary() {
        main.showLibrary();
    }

    private void addExamples() {
        try {
            main.getPromptService().addExamplePrompts();
            main.showStatus("Added 4 example prompts");
            refresh();
            main.refreshSidebar();
        } catch (SQLException e) {
            main.getUi().error("Could not add the examples", e.getMessage());
        }
    }
}
