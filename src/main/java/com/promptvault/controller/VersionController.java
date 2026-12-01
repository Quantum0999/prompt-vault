package com.promptvault.controller;

import com.promptvault.model.Prompt;
import com.promptvault.model.Prompt.PromptVersion;
import com.promptvault.service.PromptService;
import com.promptvault.service.PromptService.DiffLine;
import com.promptvault.ui.Ui;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Version History: pick a prompt, browse its saved versions, compare any two of them and restore one.
 */
public class VersionController {

    @FXML private TextField searchField;
    @FXML private StackPane searchIcon;
    @FXML private ListView<Prompt> promptPicker;
    @FXML private VBox pickerEmpty;
    @FXML private Label pickerEmptyTitle;
    @FXML private Label pickerEmptyText;
    @FXML private Label promptTitle;
    @FXML private Label versionCountLabel;
    @FXML private ListView<PromptVersion> timeline;

    @FXML private VBox compareEmpty;
    @FXML private StackPane compareEmptyIcon;
    @FXML private Label compareEmptyTitle;
    @FXML private Label compareEmptyText;
    @FXML private Button editPromptButton;
    @FXML private VBox compareView;
    @FXML private ComboBox<PromptVersion> baseBox;
    @FXML private ComboBox<PromptVersion> targetBox;
    @FXML private StackPane arrowIcon;
    @FXML private Label addedLabel;
    @FXML private Label removedLabel;
    @FXML private Label compareCaption;
    @FXML private ListView<DiffLine> diffList;
    @FXML private Label identicalLabel;
    @FXML private Label restoreHint;
    @FXML private Button restoreButton;

    private MainController main;
    private PromptService promptService;
    private Ui ui;

    private List<Prompt> allPrompts = new ArrayList<>();
    private Map<Integer, Integer> versionCounts = new HashMap<>();
    private Prompt selectedPrompt;

    /** True while the code updates the selection controls, so their listeners do not react. */
    private boolean updating;

    @FXML
    private void initialize() {
        searchIcon.getChildren().add(Ui.icon("search", 14));
        compareEmptyIcon.getChildren().add(Ui.icon("history", 22));
        arrowIcon.getChildren().add(Ui.icon("arrow", 14));
        Ui.decorate(restoreButton, "restore", 14, null);

        // Picker row: the prompt title with its number of saved versions underneath.
        Ui.setRows(promptPicker, "picker-cell", prompt -> {
            int count = versionCounts.getOrDefault(prompt.getId(), 0);
            return new VBox(3, Ui.label(prompt.getTitle(), "cell-title"),
                    Ui.label(count == 0 ? "no versions" : Ui.plural(count, "version"), "cell-meta"));
        });
        Ui.setRows(timeline, "version-cell", this::createTimelineRow);
        Ui.setDiffRows(diffList);

        searchField.textProperty().addListener((observable, oldText, newText) -> filterPicker());
        promptPicker.getSelectionModel().selectedItemProperty().addListener((observable, oldPrompt, newPrompt) -> {
            if (!updating) {
                showPrompt(newPrompt);
            }
        });
        timeline.getSelectionModel().selectedItemProperty().addListener((observable, oldVersion, newVersion) -> {
            if (!updating && newVersion != null) {
                compareWithCurrent(newVersion);
            }
        });
        baseBox.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (!updating) {
                updating = true;
                timeline.getSelectionModel().select(newValue);
                updating = false;
                updateComparison();
            }
        });
        targetBox.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (!updating) {
                updateComparison();
            }
        });
    }

    public void setup(MainController main) {
        this.main = main;
        this.promptService = main.getPromptService();
        this.ui = main.getUi();
    }

    /** One entry in the version list: a "v3" (or "current") badge, when it was saved, and an optional note. */
    private Node createTimelineRow(PromptVersion version) {
        Label badge = Ui.label(version.isCurrent() ? "current" : "v" + version.getVersionNumber(), "version-badge");
        if (version.isCurrent()) {
            badge.getStyleClass().add("version-current");
        }
        String time = version.isCurrent() ? Ui.relative(version.getSavedAt()) : Ui.dateTime(version.getSavedAt());
        HBox top = new HBox(8, badge, Ui.label(time, "cell-meta"));
        top.getStyleClass().add("cell-top");
        VBox row = new VBox(4, top);
        if (!version.getNote().isBlank()) {
            Label note = Ui.label(version.getNote(), "version-note");
            note.setWrapText(true);
            row.getChildren().add(note);
        }
        return row;
    }

    /** Reloads prompts and versions. Called each time the History section is shown. */
    public void refresh() {
        try {
            allPrompts = promptService.getAllPrompts();
            versionCounts = promptService.countVersionsByPrompt();
        } catch (SQLException e) {
            ui.error("Could not load the history", e.getMessage());
            return;
        }
        selectPrompt(selectedPrompt == null ? 0 : selectedPrompt.getId());
    }

    /** Shows the history of one prompt, for example after clicking History in the library. */
    public void selectPrompt(int promptId) {
        selectedPrompt = null;
        for (Prompt prompt : allPrompts) {
            if (prompt.getId() == promptId) {
                selectedPrompt = prompt;
            }
        }
        if (selectedPrompt != null && !selectedPrompt.getTitle().toLowerCase().contains(searchText())) {
            searchField.clear();
        }
        filterPicker();
        showPrompt(selectedPrompt);
    }

    public void focusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    private String searchText() {
        return searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
    }

    private void filterPicker() {
        List<Prompt> matches = new ArrayList<>();
        for (Prompt prompt : allPrompts) {
            if (prompt.getTitle().toLowerCase().contains(searchText())) {
                matches.add(prompt);
            }
        }
        updating = true;
        promptPicker.getItems().setAll(matches);
        promptPicker.getSelectionModel().clearSelection();
        if (matches.contains(selectedPrompt)) {
            promptPicker.getSelectionModel().select(selectedPrompt);
        }
        updating = false;

        pickerEmpty.setVisible(matches.isEmpty());
        pickerEmptyTitle.setText(allPrompts.isEmpty() ? "No prompts yet" : "No matches");
        pickerEmptyText.setText(allPrompts.isEmpty()
                ? "Create a prompt in the library. Each time you change and save it, the previous text appears here."
                : "No prompt title contains that text.");
    }

    /** Shows the versions of a prompt and compares the newest saved version with the current text. */
    private void showPrompt(Prompt prompt) {
        selectedPrompt = prompt;
        if (prompt == null) {
            promptTitle.setText("Versions");
            versionCountLabel.setText("");
            timeline.getItems().clear();
            showCompareEmpty("Choose a prompt", "Select a prompt on the left to see its saved versions and compare them.", false);
            return;
        }
        promptTitle.setText(prompt.getTitle());
        List<PromptVersion> entries = new ArrayList<>();
        entries.add(PromptVersion.current(prompt));
        try {
            entries.addAll(promptService.getVersions(prompt.getId()));
        } catch (SQLException e) {
            ui.error("Could not load versions", e.getMessage());
        }
        versionCountLabel.setText(String.valueOf(entries.size() - 1));
        updating = true;
        timeline.getItems().setAll(entries);
        baseBox.getItems().setAll(entries);
        targetBox.getItems().setAll(entries);
        updating = false;

        if (entries.size() == 1) {
            timeline.getSelectionModel().select(0);
            showCompareEmpty("No saved versions yet",
                    "Each time you change this prompt's text and save it, the previous text is kept here.", true);
        } else {
            compareWithCurrent(entries.get(1));
        }
    }

    private void showCompareEmpty(String title, String text, boolean showEditButton) {
        compareEmptyTitle.setText(title);
        compareEmptyText.setText(text);
        Ui.show(editPromptButton, showEditButton);
        compareEmpty.setVisible(true);
        compareView.setVisible(false);
    }

    /** Selects a version and compares it with the current text (or, for Current, the newest version with it). */
    private void compareWithCurrent(PromptVersion version) {
        List<PromptVersion> entries = timeline.getItems();
        if (entries.size() < 2) {
            return;
        }
        updating = true;
        timeline.getSelectionModel().select(version);
        baseBox.setValue(version.isCurrent() ? entries.get(1) : version);
        targetBox.setValue(entries.get(0));
        updating = false;
        updateComparison();
    }

    private void updateComparison() {
        PromptVersion base = baseBox.getValue();
        PromptVersion target = targetBox.getValue();
        if (base == null || target == null) {
            return;
        }
        compareEmpty.setVisible(false);
        compareView.setVisible(true);

        List<DiffLine> lines = promptService.compareLines(base.getContent(), target.getContent());
        int added = 0;
        int removed = 0;
        for (DiffLine line : lines) {
            if (line.type() == '+') {
                added++;
            } else if (line.type() == '-') {
                removed++;
            }
        }
        diffList.getItems().setAll(lines);
        diffList.scrollTo(0);
        addedLabel.setText("+" + added);
        removedLabel.setText("−" + removed);
        identicalLabel.setVisible(added + removed == 0);
        diffList.setVisible(added + removed > 0);
        compareCaption.setText("Comparing " + describe(base) + " with " + describe(target)
                + ".  − only in the first, + only in the second.");

        restoreButton.setDisable(base.isCurrent());
        restoreButton.setText(base.isCurrent() ? "Restore" : "Restore " + base.getLabel());
        restoreHint.setText(base.isCurrent() ? "Pick an older version in the first box to restore it."
                : "Restoring saves the current text as a new version first, so nothing is lost.");
    }

    private String describe(PromptVersion version) {
        return version.isCurrent() ? "the current text" : version.getLabel() + " (" + Ui.dateTime(version.getSavedAt()) + ")";
    }

    @FXML
    private void restoreVersion() {
        PromptVersion version = baseBox.getValue();
        if (selectedPrompt == null || version == null || version.isCurrent()) {
            return;
        }
        if (!ui.confirm("Restore " + version.getLabel() + "?", "The prompt's current text will be saved as a new "
                + "version first, so you can switch back at any time.", "Restore version", false)) {
            return;
        }
        try {
            promptService.restoreVersion(selectedPrompt.getId(), version);
            main.showStatus("Restored " + version.getLabel());
            main.refreshSidebar();
            refresh();   // Now compares the text saved just before the restore with the restored text.
        } catch (SQLException | IllegalArgumentException e) {
            ui.error("Could not restore the version", e.getMessage());
        }
    }

    @FXML
    private void openInLibrary() {
        if (selectedPrompt != null) {
            main.openPrompt(selectedPrompt.getId());
        }
    }
}
