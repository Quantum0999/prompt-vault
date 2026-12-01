package com.promptvault.controller;

import com.promptvault.model.Prompt;
import com.promptvault.service.AgentFileService;
import com.promptvault.service.AgentFileService.AgentInstall;
import com.promptvault.service.AgentFileService.AgentTarget;
import com.promptvault.service.AgentFileService.SyncStatus;
import com.promptvault.service.PromptService.DiffLine;
import com.promptvault.ui.Ui;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent Files: install library prompts into the instruction files that AI coding assistants read
 * (CLAUDE.md, .cursorrules, ...) and keep those files in sync with the library.
 */
public class AgentController {

    @FXML private Label countLabel;
    @FXML private Button newButton;
    @FXML private ListView<AgentInstall> installList;
    @FXML private VBox listEmpty;

    @FXML private VBox emptyState;
    @FXML private StackPane emptyIcon;

    @FXML private VBox form;
    @FXML private Label formTitle;
    @FXML private Button installButton;
    @FXML private TextField pathField;
    @FXML private Button chooseButton;
    @FXML private Button sampleButton;
    @FXML private ComboBox<AgentTarget> targetBox;
    @FXML private Label targetPathLabel;
    @FXML private Label replaceWarning;
    @FXML private Label selectedCountLabel;
    @FXML private ListView<Prompt> promptChoices;
    @FXML private TextArea previewArea;

    @FXML private VBox detail;
    @FXML private Label detailProject;
    @FXML private Label detailFile;
    @FXML private Label statusChip;
    @FXML private Button refreshButton;
    @FXML private Button primaryButton;
    @FXML private Label filePathLabel;
    @FXML private Label toolLabel;
    @FXML private Label promptsLabel;
    @FXML private Label writtenLabel;
    @FXML private Label statusExplanation;
    @FXML private Label diffCaption;
    @FXML private ListView<DiffLine> diffList;

    private MainController main;
    private AgentFileService agentService;
    private Ui ui;

    /** The status of each install (by id), worked out when the list is loaded. */
    private final Map<Integer, SyncStatus> statuses = new HashMap<>();
    /** Whether each prompt is ticked in the install form, by prompt id. */
    private final Map<Integer, BooleanProperty> promptChecks = new HashMap<>();
    private AgentInstall selected;
    /** Waits until typing in the folder field pauses before checking the disk again. */
    private final PauseTransition pathDelay = new PauseTransition(Duration.millis(250));
    private boolean changingSelection;

    @FXML
    private void initialize() {
        Ui.decorate(newButton, "plus", 15, "Install prompts into a project");
        Ui.decorate(refreshButton, "restore", 14, "Check the file again");
        emptyIcon.getChildren().add(Ui.icon("agents", 22));

        // List row: project name, then the file name and a coloured sync status.
        Ui.setRows(installList, "prompt-cell", install -> {
            SyncStatus status = statusOf(install);
            Label statusLabel = Ui.label("● " + status.getLabel(), "sync-label");
            statusLabel.getStyleClass().add(status == SyncStatus.IN_SYNC ? "sync-ok" : "sync-warn");
            return new VBox(3, Ui.label(install.getProjectName(), "cell-title"),
                    new HBox(8, Ui.label(install.getTarget().getRelativePath(), "cell-meta"), statusLabel));
        });
        installList.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
            if (!changingSelection && newValue != null) {
                showDetail(newValue);
            }
        });
        Ui.setDiffRows(diffList);

        targetBox.getItems().setAll(AgentTarget.values());
        targetBox.valueProperty().addListener((observable, oldValue, newValue) -> updatePreview());
        pathField.textProperty().addListener((observable, oldValue, newValue) -> pathDelay.playFromStart());
        pathDelay.setOnFinished(event -> updatePreview());
        promptChoices.setCellFactory(CheckBoxListCell.forListView(prompt -> promptChecks.get(prompt.getId())));
        Ui.show(sampleButton, Files.isDirectory(ContextController.SAMPLE_PROJECT));
    }

    public void setup(MainController main) {
        this.main = main;
        this.agentService = main.getAgentFileService();
        this.ui = main.getUi();
    }

    private SyncStatus statusOf(AgentInstall install) {
        return statuses.getOrDefault(install.getId(), SyncStatus.IN_SYNC);
    }

    /** Reloads the installs and checks every file on disk. Called each time the section is shown. */
    public void refresh() {
        List<AgentInstall> installs;
        try {
            installs = agentService.getInstalls();
            statuses.clear();
            for (AgentInstall install : installs) {
                statuses.put(install.getId(), agentService.getStatus(install));
            }
        } catch (SQLException | IOException e) {
            ui.error("Could not check agent files", e.getMessage());
            return;
        }
        changingSelection = true;
        installList.getItems().setAll(installs);
        changingSelection = false;
        countLabel.setText(installs.isEmpty() ? "" : String.valueOf(installs.size()));
        listEmpty.setVisible(installs.isEmpty());

        if (!form.isVisible()) {
            AgentInstall stillThere = selected == null ? null : findInList(selected.getProjectFolder(), selected.getTarget());
            if (stillThere != null) {
                showDetail(stillThere);
            } else if (!installs.isEmpty()) {
                showDetail(installs.get(0));
            } else {
                showOnly(emptyState);
            }
        }
    }

    private AgentInstall findInList(Path folder, AgentTarget target) {
        for (AgentInstall install : installList.getItems()) {
            if (install.getProjectFolder().equals(folder) && install.getTarget() == target) {
                return install;
            }
        }
        return null;
    }

    private void showOnly(VBox pane) {
        emptyState.setVisible(pane == emptyState);
        form.setVisible(pane == form);
        detail.setVisible(pane == detail);
    }

    // ----- Install form -------------------------------------------------------------------

    @FXML
    private void startInstall() {
        openForm(null);
    }

    @FXML
    private void editPrompts() {
        if (selected != null) {
            openForm(selected);
        }
    }

    /** Opens the form, empty for a new install or filled in from an existing one. */
    private void openForm(AgentInstall existing) {
        List<Prompt> prompts;
        try {
            prompts = main.getPromptService().getAllPrompts();
        } catch (SQLException e) {
            ui.error("Could not load prompts", e.getMessage());
            return;
        }
        if (prompts.isEmpty()) {
            ui.info("Your library is empty", "Create a prompt in the library first, then install it into a project.");
            return;
        }
        promptChecks.clear();
        for (Prompt prompt : prompts) {
            BooleanProperty checked = new SimpleBooleanProperty(
                    existing != null && existing.getPromptIds().contains(prompt.getId()));
            checked.addListener((observable, oldValue, newValue) -> updatePreview());
            promptChecks.put(prompt.getId(), checked);
        }
        promptChoices.getItems().setAll(prompts);

        // An existing install keeps its folder and tool; changing them would start a second install.
        for (Node control : List.of(pathField, chooseButton, sampleButton, targetBox)) {
            control.setDisable(existing != null);
        }
        if (existing == null) {
            formTitle.setText("Install prompts");
            installButton.setText("Install");
            pathField.setText(main.getDatabase().getSetting(ContextController.LAST_FOLDER_SETTING, ""));
            targetBox.setValue(AgentTarget.CLAUDE_CODE);
        } else {
            formTitle.setText("Edit prompts in " + existing.getTarget().getRelativePath());
            installButton.setText("Save and update file");
            pathField.setText(existing.getProjectFolder().toString());
            targetBox.setValue(existing.getTarget());
        }
        changingSelection = true;
        installList.getSelectionModel().clearSelection();
        changingSelection = false;
        showOnly(form);
        updatePreview();
    }

    @FXML
    private void cancelForm() {
        form.setVisible(false);
        refresh();
    }

    /** The ticked prompts, in library order. */
    private List<Prompt> checkedPrompts() {
        List<Prompt> checked = new ArrayList<>();
        for (Prompt prompt : promptChoices.getItems()) {
            if (promptChecks.get(prompt.getId()).get()) {
                checked.add(prompt);
            }
        }
        return checked;
    }

    /** Updates the file path, the replace warning and the file preview as the form changes. */
    private void updatePreview() {
        if (promptChecks.isEmpty()) {
            return;
        }
        List<Prompt> checked = checkedPrompts();
        selectedCountLabel.setText(checked.size() + " of " + promptChoices.getItems().size());
        previewArea.setText(checked.isEmpty() ? "Tick the prompts to include." : agentService.buildContent(checked));

        AgentTarget target = targetBox.getValue();
        Path folder = folderFromField();
        installButton.setDisable(folder == null || target == null || checked.isEmpty());

        String warning = "";
        if (folder == null) {
            targetPathLabel.setText(pathField.getText().isBlank() ? "Choose a project folder" : "That folder does not exist");
        } else if (target != null) {
            targetPathLabel.setText(folder.resolve(target.getRelativePath()).toString());
            try {
                if (agentService.wouldReplaceUntrackedFile(folder, target)) {
                    warning = target.getRelativePath() + " already exists here. A .bak copy of it is kept "
                            + "before it is replaced.";
                }
            } catch (SQLException e) {
                System.err.println("Could not check the existing file: " + e.getMessage());
            }
        }
        replaceWarning.setText(warning);
        Ui.show(replaceWarning, !warning.isEmpty());
    }

    /** The folder typed in the form, or null if it is not an existing folder. */
    private Path folderFromField() {
        try {
            return main.getContextService().validateProjectFolder(pathField.getText());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @FXML
    private void chooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Choose the project to install into");
        if (folderFromField() != null) {
            chooser.setInitialDirectory(folderFromField().toFile());
        }
        File folder = chooser.showDialog(main.getStage());
        if (folder != null) {
            pathField.setText(folder.getAbsolutePath());
        }
    }

    @FXML
    private void useSampleProject() {
        pathField.setText(ContextController.SAMPLE_PROJECT.toAbsolutePath().toString());
    }

    @FXML
    private void install() {
        Path folder = folderFromField();
        AgentTarget target = targetBox.getValue();
        List<Prompt> prompts = checkedPrompts();
        if (folder == null || target == null) {
            ui.error("Cannot install yet", "Choose an existing project folder and a tool.");
            return;
        }
        try {
            Path backup = agentService.install(folder, target, prompts);
            main.showStatus("Wrote " + Ui.plural(prompts.size(), "prompt") + " to " + target.getRelativePath()
                    + (backup == null ? "" : " · previous file kept as " + backup.getFileName()));
            form.setVisible(false);
            refresh();
            showDetail(findInList(folder, target));
            main.refreshSidebar();
        } catch (IllegalArgumentException e) {
            ui.error("Cannot install yet", e.getMessage());
        } catch (IOException | SQLException e) {
            ui.error("Could not write the file", e.getMessage());
        }
    }

    // ----- Details ------------------------------------------------------------------------

    private void showDetail(AgentInstall install) {
        selected = install;
        changingSelection = true;
        installList.getSelectionModel().select(install);
        changingSelection = false;
        showOnly(detail);

        SyncStatus status = statusOf(install);
        String fileName = install.getTarget().getRelativePath();
        detailProject.setText(install.getProjectName());
        detailFile.setText(fileName);
        statusChip.setText(status.getLabel());
        statusChip.getStyleClass().removeAll("status-dirty", "status-ok");
        statusChip.getStyleClass().add(status == SyncStatus.IN_SYNC ? "status-ok" : "status-dirty");
        filePathLabel.setText(install.getFilePath().toString());
        toolLabel.setText(install.getTarget().getToolName());
        writtenLabel.setText(Ui.dateTime(install.getInstalledAt()));

        try {
            List<String> titles = new ArrayList<>();
            for (Prompt prompt : agentService.getPrompts(install)) {
                titles.add(prompt.getTitle());
            }
            promptsLabel.setText(titles.isEmpty() ? "None (the prompts were deleted)" : String.join(", ", titles));
            showStatusDetails(install, status, fileName);
        } catch (SQLException | IOException e) {
            ui.error("Could not read the file", e.getMessage());
        }
    }

    /** Explains the status, picks the main action and shows the matching comparison. */
    private void showStatusDetails(AgentInstall install, SyncStatus status, String fileName)
            throws SQLException, IOException {
        String onDisk = agentService.readFile(install);
        String fromVault = agentService.buildCurrentContent(install);
        String action = null;
        switch (status) {
            case PROJECT_EDITED -> {
                statusExplanation.setText(fileName + " was changed in the project after Prompt Vault wrote it. "
                        + "Overwrite it with your prompts (a .bak copy of the edited file is kept), "
                        + "or stop syncing to keep the edits.");
                action = "Overwrite file";
                showDiff(install.getInstalledContent(), onDisk,
                        "Edits made in the project.  − as Prompt Vault wrote it,  + as it is now.");
            }
            case VAULT_UPDATED -> {
                statusExplanation.setText("Prompts in this file changed in your library since it was written.");
                action = "Update file";
                showDiff(onDisk, fromVault, "What updating will change in " + fileName + ".");
            }
            case MISSING -> {
                statusExplanation.setText(fileName + " is no longer in the project.");
                action = "Recreate file";
                showDiff("", fromVault, "What will be written.");
            }
            default -> {
                statusExplanation.setText("The file in the project matches your prompts.");
                showDiff(onDisk, onDisk, "Contents of " + fileName + ".");
            }
        }
        primaryButton.setText(action);
        Ui.show(primaryButton, action != null);
    }

    /** Shows the comparison and scrolls to just above the first changed line, so the change is visible at once. */
    private void showDiff(String oldText, String newText, String caption) {
        diffCaption.setText(caption);
        List<DiffLine> lines = main.getPromptService().compareLines(oldText, newText);
        diffList.getItems().setAll(lines);
        int firstChange = 0;
        while (firstChange < lines.size() && lines.get(firstChange).type() == ' ') {
            firstChange++;
        }
        diffList.scrollTo(firstChange == lines.size() ? 0 : Math.max(0, firstChange - 3));
    }

    @FXML
    private void checkAgain() {
        refresh();
        main.showStatus("Checked " + (selected == null ? "files" : selected.getTarget().getRelativePath()));
    }

    @FXML
    private void runPrimaryAction() {
        if (selected == null) {
            return;
        }
        String fileName = selected.getTarget().getRelativePath();
        if (statusOf(selected) == SyncStatus.PROJECT_EDITED && !ui.confirm("Overwrite " + fileName + "?",
                "The edits made in the project will be replaced by your prompts. A .bak copy of the edited file "
                        + "is kept next to it.", "Overwrite", false)) {
            return;
        }
        try {
            Path backup = agentService.updateFile(selected);
            main.showStatus("Updated " + fileName + (backup == null ? "" : " · edits kept in " + backup.getFileName()));
            refresh();
        } catch (IllegalArgumentException e) {
            ui.error("Cannot update " + fileName, e.getMessage());
        } catch (IOException | SQLException e) {
            ui.error("Could not write the file", e.getMessage());
        }
    }

    @FXML
    private void stopSyncing() {
        if (selected == null) {
            return;
        }
        String fileName = selected.getTarget().getRelativePath();
        if (!ui.confirm("Stop syncing " + fileName + "?", "The file stays in " + selected.getProjectName()
                + " exactly as it is. Prompt Vault just stops tracking it.", "Stop syncing", false)) {
            return;
        }
        try {
            agentService.stopSyncing(selected);
            selected = null;
            main.showStatus("Stopped syncing " + fileName);
            refresh();
            main.refreshSidebar();
        } catch (SQLException e) {
            ui.error("Could not stop syncing", e.getMessage());
        }
    }
}
