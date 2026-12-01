package com.promptvault.controller;

import com.promptvault.model.Prompt;
import com.promptvault.service.PromptService;
import com.promptvault.ui.Ui;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.List;
import java.util.TreeSet;

/**
 * The Prompt Library: a searchable, filterable list of prompts and an editor for the selected one.
 */
public class PromptController {

    private static final String ALL_CATEGORIES = "All categories";
    private static final List<String> SUGGESTED_CATEGORIES = List.of(
            "General", "Refactoring", "Debugging", "Testing", "Documentation", "Code Review", "Architecture");

    @FXML private Label countLabel;
    @FXML private Button newButton;
    @FXML private TextField searchField;
    @FXML private StackPane searchIcon;
    @FXML private ComboBox<String> categoryFilter;
    @FXML private ToggleButton favouritesFilter;
    @FXML private ListView<Prompt> promptList;
    @FXML private VBox listEmpty;
    @FXML private Label listEmptyTitle;
    @FXML private Label listEmptyText;

    @FXML private VBox editorEmpty;
    @FXML private StackPane editorEmptyIcon;
    @FXML private VBox editor;
    @FXML private Label statusLabel;
    @FXML private ToggleButton favouriteButton;
    @FXML private Button historyButton;
    @FXML private Button copyButton;
    @FXML private Button deleteButton;
    @FXML private Button discardButton;
    @FXML private Button saveButton;
    @FXML private TextField titleField;
    @FXML private TextField descriptionField;
    @FXML private ComboBox<String> categoryBox;
    @FXML private TextField tagsField;
    @FXML private TextArea promptEditor;
    @FXML private Label contentStats;
    @FXML private Label createdLabel;
    @FXML private Label modifiedLabel;
    @FXML private Label versionsLabel;
    @FXML private Label breadcrumbCategory;
    @FXML private Label breadcrumbTitle;

    private MainController main;
    private PromptService promptService;
    private Ui ui;

    /** The prompt as last saved (or a blank prompt while creating a new one). Null when the editor is closed. */
    private Prompt savedPrompt;

    /** True while the code itself changes the list selection, so the change is not treated as a user click. */
    private boolean changingSelection;

    @FXML
    private void initialize() {
        Ui.decorate(newButton, "plus", 15, "New prompt");
        Ui.decorate(favouriteButton, "star", 15, "Star");
        Ui.decorate(historyButton, "history", 15, "Version history");
        Ui.decorate(copyButton, "copy", 15, "Copy prompt text");
        Ui.decorate(deleteButton, "trash", 15, "Delete prompt");
        Ui.decorate(favouritesFilter, "star", 13, "Show starred prompts only");
        searchIcon.getChildren().add(Ui.icon("search", 14));
        editorEmptyIcon.getChildren().add(Ui.icon("library", 22));

        Ui.setRows(promptList, "prompt-cell", this::createListRow);
        promptList.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldPrompt, newPrompt) -> onListSelection(newPrompt));

        searchField.textProperty().addListener((observable, oldText, newText) -> reloadList());
        categoryFilter.valueProperty().addListener((observable, oldValue, newValue) -> reloadList());
        favouritesFilter.selectedProperty().addListener((observable, oldValue, newValue) -> reloadList());

        titleField.textProperty().addListener((observable, oldText, newText) -> updateEditorState());
        descriptionField.textProperty().addListener((observable, oldText, newText) -> updateEditorState());
        categoryBox.getEditor().textProperty().addListener((observable, oldText, newText) -> updateEditorState());
        tagsField.textProperty().addListener((observable, oldText, newText) -> updateEditorState());
        promptEditor.textProperty().addListener((observable, oldText, newText) -> updateEditorState());
    }

    public void setup(MainController main) {
        this.main = main;
        this.promptService = main.getPromptService();
        this.ui = main.getUi();
        new Ui.SuggestionPopup(promptEditor, promptService);
    }

    /** A two-line list row: the title (with a star if starred), then category, last edit and an "example" tag. */
    private Node createListRow(Prompt prompt) {
        Label title = Ui.label(prompt.getTitle(), "cell-title");
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        HBox top = new HBox(6, title);
        top.getStyleClass().add("cell-top");
        if (prompt.isFavourite()) {
            Node star = Ui.icon("star", 12);
            star.getStyleClass().add("star-filled");
            top.getChildren().add(star);
        }
        HBox bottom = new HBox(8, Ui.label(prompt.getCategory() + " · " + Ui.relative(prompt.getUpdatedAt()), "cell-meta"));
        bottom.getStyleClass().add("cell-meta-row");
        if (prompt.isExample()) {
            bottom.getChildren().add(Ui.label("example", "cell-tag"));
        }
        return new VBox(3, top, bottom);
    }

    /**
     * Called whenever the library is shown. Reloads the data but keeps any unsaved edits. If the prompt
     * was deleted elsewhere (for example by "Remove examples"), unsaved edits stay and saving creates it again.
     */
    public void refresh() {
        reloadCategories();
        reloadList();
        if (savedPrompt != null && !savedPrompt.isNew()) {
            try {
                Prompt latest = promptService.getPrompt(savedPrompt.getId());
                if (latest == null && isDirty()) {
                    savedPrompt = new Prompt();
                    createdLabel.setText("–");
                    modifiedLabel.setText("–");
                    versionsLabel.setText("–");
                    updateEditorState();
                } else if (latest == null) {
                    closeEditor();
                } else if (!isDirty()) {
                    loadIntoEditor(latest);
                }
            } catch (SQLException e) {
                ui.error("Could not reload the prompt", e.getMessage());
            }
        }
    }

    // ----- List ---------------------------------------------------------------------------

    private void reloadList() {
        String category = categoryFilter.getValue();
        if (category == null || ALL_CATEGORIES.equals(category)) {
            category = "";
        }
        try {
            List<Prompt> prompts = promptService.searchPrompts(searchField.getText(), category, favouritesFilter.isSelected());
            changingSelection = true;
            promptList.getItems().setAll(prompts);
            selectInList(savedPrompt == null ? 0 : savedPrompt.getId());
            changingSelection = false;

            int total = promptService.countPrompts();
            countLabel.setText(prompts.size() == total ? Ui.plural(total, "prompt")
                    : prompts.size() + " of " + Ui.plural(total, "prompt"));
            listEmpty.setVisible(prompts.isEmpty());
            listEmptyTitle.setText(total == 0 ? "No prompts yet" : "No matches");
            listEmptyText.setText(total == 0 ? "Create your first prompt with the New button."
                    : "Try a different search or clear the filters.");
        } catch (SQLException e) {
            changingSelection = false;
            ui.error("Could not load prompts", e.getMessage());
        }
    }

    /** Fills the category filter (categories in use) and the editor's category box (also common suggestions). */
    private void reloadCategories() {
        try {
            TreeSet<String> categories = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            categories.addAll(promptService.getCategoryCounts().keySet());

            String currentFilter = categoryFilter.getValue();
            categoryFilter.getItems().setAll(ALL_CATEGORIES);
            categoryFilter.getItems().addAll(categories);
            categoryFilter.setValue(categoryFilter.getItems().contains(currentFilter) ? currentFilter : ALL_CATEGORIES);

            categories.addAll(SUGGESTED_CATEGORIES);
            String typed = categoryBox.getEditor().getText();
            categoryBox.getItems().setAll(categories);
            categoryBox.getEditor().setText(typed);
        } catch (SQLException e) {
            ui.error("Could not load categories", e.getMessage());
        }
    }

    private void selectInList(int promptId) {
        promptList.getSelectionModel().clearSelection();
        for (Prompt prompt : promptList.getItems()) {
            if (prompt.getId() == promptId) {
                promptList.getSelectionModel().select(prompt);
            }
        }
    }

    private void onListSelection(Prompt newPrompt) {
        if (changingSelection || newPrompt == null || (savedPrompt != null && savedPrompt.getId() == newPrompt.getId())) {
            return;
        }
        if (confirmDiscardChanges()) {
            loadIntoEditor(newPrompt);
            return;
        }
        // The user kept their edits: put the selection back on the prompt being edited, after this event.
        Platform.runLater(() -> {
            changingSelection = true;
            selectInList(savedPrompt == null ? 0 : savedPrompt.getId());
            changingSelection = false;
        });
    }

    /** Opens a specific prompt, clearing any filters that would hide it. */
    public void selectPrompt(int promptId) {
        if (!confirmDiscardChanges()) {
            return;
        }
        try {
            Prompt prompt = promptService.getPrompt(promptId);
            if (prompt != null) {
                loadIntoEditor(prompt);
                applyFilter(null, false);
                promptList.scrollTo(promptList.getSelectionModel().getSelectedIndex());
            }
        } catch (SQLException e) {
            ui.error("Could not open the prompt", e.getMessage());
        }
    }

    /** Filters the list from the sidebar: one category, or starred prompts when category is null. */
    public void applyFilter(String category, boolean starredOnly) {
        searchField.clear();
        favouritesFilter.setSelected(starredOnly);
        categoryFilter.setValue(category == null ? ALL_CATEGORIES : category);
        reloadList();
    }

    public void focusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    // ----- Editor -------------------------------------------------------------------------

    @FXML
    public void startNewPrompt() {
        if (confirmDiscardChanges()) {
            changingSelection = true;
            promptList.getSelectionModel().clearSelection();
            changingSelection = false;
            loadIntoEditor(new Prompt());
            titleField.requestFocus();
        }
    }

    private void loadIntoEditor(Prompt prompt) {
        savedPrompt = prompt;
        titleField.setText(prompt.getTitle());
        descriptionField.setText(prompt.getDescription());
        categoryBox.getEditor().setText(prompt.getCategory());
        categoryBox.setValue(prompt.getCategory());
        tagsField.setText(prompt.getTags());
        promptEditor.setText(prompt.getContent());
        promptEditor.positionCaret(0);
        promptEditor.setScrollTop(0);
        favouriteButton.setSelected(prompt.isFavourite());

        createdLabel.setText(prompt.isNew() ? "–" : Ui.dateTime(prompt.getCreatedAt()));
        modifiedLabel.setText(prompt.isNew() ? "–" : Ui.relative(prompt.getUpdatedAt()));
        versionsLabel.setText("–");
        if (!prompt.isNew()) {
            try {
                int versions = promptService.countVersions(prompt.getId());
                versionsLabel.setText(versions == 0 ? "None yet" : String.valueOf(versions));
            } catch (SQLException e) {
                System.err.println("Could not count versions: " + e.getMessage());
            }
        }
        editor.setVisible(true);
        editorEmpty.setVisible(false);
        updateEditorState();
    }

    private void closeEditor() {
        savedPrompt = null;
        editor.setVisible(false);
        editorEmpty.setVisible(true);
        changingSelection = true;
        promptList.getSelectionModel().clearSelection();
        changingSelection = false;
    }

    /** Updates the status chip, breadcrumb, buttons and character count to match the fields. */
    private void updateEditorState() {
        if (savedPrompt == null) {
            return;
        }
        boolean dirty = isDirty();
        boolean isNew = savedPrompt.isNew();

        statusLabel.setText(isNew ? "New" : dirty ? "Unsaved" : "Saved");
        statusLabel.getStyleClass().remove("status-dirty");
        if (dirty && !isNew) {
            statusLabel.getStyleClass().add("status-dirty");
        }
        breadcrumbCategory.setText(currentCategory());
        breadcrumbTitle.setText(titleField.getText().isBlank() ? "Untitled" : titleField.getText().trim());

        saveButton.setDisable(!dirty);
        discardButton.setText(isNew ? "Cancel" : "Discard");
        Ui.show(discardButton, isNew || dirty);
        historyButton.setDisable(isNew);
        Ui.show(deleteButton, !isNew);

        int characters = promptEditor.getText().length();
        contentStats.setText(Ui.number(characters) + " chars · ~" + Ui.number((characters + 3) / 4) + " tokens");
    }

    private String currentCategory() {
        String category = categoryBox.getEditor().getText().trim();
        return category.isEmpty() ? PromptService.DEFAULT_CATEGORY : category;
    }

    /** Compares the fields with the saved prompt to find out whether anything was edited. */
    private boolean isDirty() {
        return savedPrompt != null && (!titleField.getText().trim().equals(savedPrompt.getTitle().trim())
                || !descriptionField.getText().trim().equals(savedPrompt.getDescription().trim())
                || !currentCategory().equals(savedPrompt.getCategory())
                || !String.join(", ", Prompt.parseTags(tagsField.getText())).equals(savedPrompt.getTags())
                || !promptEditor.getText().equals(savedPrompt.getContent()));
    }

    /** Returns true if it is safe to leave the current prompt (no edits, or the user chose to discard them). */
    public boolean confirmDiscardChanges() {
        if (!isDirty()) {
            return true;
        }
        String name = titleField.getText().isBlank() ? "this new prompt" : "“" + titleField.getText().trim() + "”";
        if (!ui.confirm("Discard unsaved changes?", "Your changes to " + name + " have not been saved.",
                "Discard changes", true)) {
            return false;
        }
        discardChanges();
        return true;
    }

    @FXML
    public void savePrompt() {
        if (savedPrompt == null || !isDirty()) {
            return;
        }
        Prompt prompt = new Prompt(titleField.getText(), descriptionField.getText(), promptEditor.getText(),
                categoryBox.getEditor().getText(), tagsField.getText());
        prompt.setId(savedPrompt.getId());
        prompt.setFavourite(favouriteButton.isSelected());
        try {
            String message;
            if (prompt.isNew()) {
                promptService.createPrompt(prompt);
                message = "Prompt created";
            } else {
                boolean contentChanged = !prompt.getContent().equals(savedPrompt.getContent());
                promptService.updatePrompt(prompt);
                message = contentChanged ? "Saved · previous version kept in history" : "Changes saved";
            }
            loadIntoEditor(promptService.getPrompt(prompt.getId()));
            reloadCategories();
            reloadList();
            main.refreshSidebar();
            main.showStatus(message);
        } catch (IllegalArgumentException e) {
            ui.error("Not saved yet", e.getMessage());
            (titleField.getText().isBlank() ? titleField : promptEditor).requestFocus();
        } catch (SQLException e) {
            ui.error("Could not save the prompt", e.getMessage());
        }
    }

    @FXML
    private void discardChanges() {
        if (savedPrompt != null && savedPrompt.isNew()) {
            closeEditor();
        } else if (savedPrompt != null) {
            loadIntoEditor(savedPrompt);
        }
    }

    @FXML
    private void toggleFavourite() {
        if (savedPrompt == null || savedPrompt.isNew()) {
            return;   // A new prompt keeps the choice and stores it when it is first saved.
        }
        boolean favourite = favouriteButton.isSelected();
        try {
            promptService.setFavourite(savedPrompt.getId(), favourite);
            savedPrompt.setFavourite(favourite);
            reloadList();
            main.refreshSidebar();
            main.showStatus(favourite ? "Starred" : "Removed star");
        } catch (SQLException e) {
            favouriteButton.setSelected(!favourite);
            ui.error("Could not update the favourite", e.getMessage());
        }
    }

    @FXML
    private void copyPrompt() {
        if (promptEditor.getText().isBlank()) {
            main.showStatus("Nothing to copy yet");
        } else {
            main.copyToClipboard(promptEditor.getText(), "Prompt copied to clipboard");
        }
    }

    @FXML
    private void openHistory() {
        if (savedPrompt != null && !savedPrompt.isNew()) {
            main.openHistory(savedPrompt.getId());
        }
    }

    @FXML
    private void deletePrompt() {
        if (savedPrompt == null || savedPrompt.isNew()) {
            return;
        }
        try {
            int versions = promptService.countVersions(savedPrompt.getId());
            String detail = versions == 0 ? "" : " and its " + Ui.plural(versions, "saved version");
            if (!ui.confirm("Delete “" + savedPrompt.getTitle() + "”?",
                    "This permanently removes the prompt" + detail + ". This cannot be undone.", "Delete prompt", true)) {
                return;
            }
            promptService.deletePrompt(savedPrompt.getId());
            closeEditor();
            reloadCategories();
            reloadList();
            main.refreshSidebar();
            main.showStatus("Prompt deleted");
        } catch (SQLException e) {
            ui.error("Could not delete the prompt", e.getMessage());
        }
    }
}
