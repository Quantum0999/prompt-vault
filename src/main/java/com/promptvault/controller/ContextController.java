package com.promptvault.controller;

import com.promptvault.model.Prompt;
import com.promptvault.service.ContextService;
import com.promptvault.service.ContextService.BuildResult;
import com.promptvault.service.ContextService.FileNode;
import com.promptvault.service.ContextService.ScanResult;
import com.promptvault.ui.Ui;
import javafx.animation.PauseTransition;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBoxTreeItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.cell.CheckBoxTreeCell;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Context Builder: choose a project folder, tick files, add instructions and export one Markdown file.
 */
public class ContextController {

    static final String LAST_FOLDER_SETTING = "context.lastFolder";
    /** The demo folder that ships with the project, used by the "Try the sample project" buttons. */
    static final Path SAMPLE_PROJECT = Path.of("sample-project");
    private static final int PREVIEW_LIMIT = 200_000;

    @FXML private TextField pathField;
    @FXML private Button chooseButton;
    @FXML private Label scanLabel;
    @FXML private Label projectLabel;
    @FXML private Button selectAllButton;
    @FXML private Button clearButton;
    @FXML private Button restoreButton;
    @FXML private HBox treeFooter;
    @FXML private Button sampleButton;
    @FXML private TreeView<FileNode> fileTree;
    @FXML private VBox treeEmpty;
    @FXML private StackPane treeEmptyIcon;
    @FXML private Label treeEmptyTitle;
    @FXML private Label treeEmptyText;
    @FXML private ProgressIndicator scanProgress;

    @FXML private ToggleGroup modeGroup;
    @FXML private ToggleButton instructionsTab;
    @FXML private ToggleButton previewTab;
    @FXML private VBox instructionsPane;
    @FXML private ComboBox<Prompt> promptBox;
    @FXML private Button clearPromptButton;
    @FXML private TextArea instructionsArea;
    @FXML private TextArea previewArea;
    @FXML private Label fileCountLabel;
    @FXML private Label sizeLabel;
    @FXML private Label tokenLabel;
    @FXML private Label warningLabel;
    @FXML private Button copyButton;
    @FXML private Button exportButton;

    private MainController main;
    private ContextService contextService;
    private Ui ui;

    private Path projectRoot;
    private CheckBoxTreeItem<FileNode> rootItem;
    private ScanResult lastScan;
    /** Files and folders the user removed from the list. They stay on disk and can be restored. */
    private final Set<Path> removedPaths = new HashSet<>();

    private boolean triedLastFolder;
    private String insertedPromptContent = "";
    private boolean changingPrompt;

    /** Waits briefly after a change, so that ticking many boxes quickly triggers only one rebuild. */
    private final PauseTransition rebuildDelay = new PauseTransition(Duration.millis(200));
    /** Increases with each rebuild, so that the result of an older, slower rebuild is ignored. */
    private int buildNumber;
    /** The folder scan in progress, cancelled if another folder is opened before it finishes. */
    private Task<ScanResult> currentScan;

    @FXML
    private void initialize() {
        Ui.decorate(chooseButton, "folder", 14, null);
        Ui.decorate(clearPromptButton, "close", 14, "Clear instructions");
        Ui.decorate(copyButton, "copy", 14, null);
        Ui.decorate(exportButton, "export", 14, null);
        treeEmptyIcon.getChildren().add(Ui.icon("folder", 22));

        fileTree.setCellFactory(tree -> createFileCell());
        fileTree.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        fileTree.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                removeItems(new ArrayList<>(fileTree.getSelectionModel().getSelectedItems()));
                event.consume();
            }
        });
        Ui.show(sampleButton, Files.isDirectory(SAMPLE_PROJECT));

        MainController.keepOneSelected(modeGroup);
        modeGroup.selectedToggleProperty().addListener((observable, oldToggle, newToggle) -> {
            previewArea.setVisible(previewTab.isSelected());
            instructionsPane.setVisible(!previewTab.isSelected());
        });
        promptBox.valueProperty().addListener((observable, oldPrompt, newPrompt) -> {
            if (!changingPrompt && newPrompt != null) {
                usePrompt(newPrompt, oldPrompt);
            }
        });
        instructionsArea.textProperty().addListener((observable, oldText, newText) -> rebuildDelay.playFromStart());
        rebuildDelay.setOnFinished(event -> rebuild());

        setFolderControlsEnabled(false);
        Ui.show(treeFooter, false);
        updateSummary(null);
    }

    public void setup(MainController main) {
        this.main = main;
        this.contextService = main.getContextService();
        this.ui = main.getUi();
        new Ui.SuggestionPopup(instructionsArea, main.getPromptService());
    }

    /**
     * A row in the file tree: check box with icon, name, file size, and a small × button that appears
     * when the row is hovered or highlighted. The × only hides the file from the list; the disk is not touched.
     */
    private CheckBoxTreeCell<FileNode> createFileCell() {
        Button removeButton = new Button();
        removeButton.getStyleClass().addAll("icon-button", "row-remove");
        Ui.decorate(removeButton, "close", 11, "Remove from this list (the file on disk is not changed)");

        CheckBoxTreeCell<FileNode> cell = new CheckBoxTreeCell<>(item -> ((CheckBoxTreeItem<FileNode>) item).selectedProperty()) {
            @Override
            public void updateItem(FileNode node, boolean empty) {
                super.updateItem(node, empty);   // puts the check box (with the file icon) in the graphic
                if (empty || node == null) {
                    setGraphic(null);
                    return;
                }
                HBox row = new HBox(6, getGraphic(), Ui.label(node.name(), "file-name"));
                if (!node.directory()) {
                    row.getChildren().add(Ui.label(Ui.fileSize(node.size()), "file-size"));
                }
                row.getChildren().add(removeButton);
                row.setAlignment(Pos.CENTER_LEFT);
                setGraphic(row);
            }
        };
        removeButton.setOnAction(event -> removeItems(List.of(cell.getTreeItem())));
        removeButton.visibleProperty().bind(cell.hoverProperty().or(cell.selectedProperty()));
        cell.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        cell.setPrefWidth(0);   // Long names shorten with "…" instead of pushing the × off screen.
        return cell;
    }

    /** Reloads the prompt list each time the section is shown, and reopens the last folder once. */
    public void refresh() {
        try {
            Prompt selected = promptBox.getValue();
            List<Prompt> prompts = main.getPromptService().getAllPrompts();
            changingPrompt = true;
            promptBox.getItems().setAll(prompts);
            promptBox.setValue(null);
            for (Prompt prompt : prompts) {
                if (selected != null && prompt.getId() == selected.getId()) {
                    promptBox.setValue(prompt);
                }
            }
        } catch (SQLException e) {
            ui.error("Could not load prompts", e.getMessage());
        }
        changingPrompt = false;

        if (!triedLastFolder) {
            triedLastFolder = true;
            String lastFolder = main.getDatabase().getSetting(LAST_FOLDER_SETTING, "");
            if (!lastFolder.isEmpty() && Files.isDirectory(Path.of(lastFolder))) {
                pathField.setText(lastFolder);
                openFolder(Path.of(lastFolder));
            }
        }
    }

    // ----- Choosing and scanning a folder -------------------------------------------------

    @FXML
    private void chooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Choose a project folder");
        if (projectRoot != null && Files.isDirectory(projectRoot)) {
            chooser.setInitialDirectory(projectRoot.toFile());
        }
        File folder = chooser.showDialog(main.getStage());
        if (folder != null) {
            pathField.setText(folder.getAbsolutePath());
            loadTypedPath();
        }
    }

    @FXML
    private void useSampleProject() {
        pathField.setText(SAMPLE_PROJECT.toAbsolutePath().toString());
        loadTypedPath();
    }

    /** Validates the path typed in the field (or chosen in the dialog) and scans it. */
    @FXML
    private void loadTypedPath() {
        try {
            Path folder = contextService.validateProjectFolder(pathField.getText());
            pathField.setText(folder.toString());
            openFolder(folder);
        } catch (IllegalArgumentException e) {
            ui.error("Cannot open that folder", e.getMessage());
        }
    }

    /** Scans the folder on a background thread, so the window stays responsive for large projects. */
    private void openFolder(Path folder) {
        Task<ScanResult> scan = new Task<>() {
            @Override
            protected ScanResult call() {
                return contextService.scanProject(folder);
            }
        };
        scan.setOnSucceeded(event -> {
            scanProgress.setVisible(false);
            projectRoot = folder;
            lastScan = scan.getValue();
            removedPaths.clear();
            main.getDatabase().saveSetting(LAST_FOLDER_SETTING, folder.toString());
            projectLabel.setText(folder.getFileName() == null ? folder.toString() : folder.getFileName().toString());
            main.getPromptService().setProjectFiles(listRelativePaths(lastScan.getRoot()));
            showTree(new HashSet<>(), new HashSet<>());
        });
        scan.setOnFailed(event -> {
            scanProgress.setVisible(false);
            ui.error("Could not read the folder", String.valueOf(scan.getException().getMessage()));
        });
        if (currentScan != null) {
            currentScan.cancel();   // A cancelled task never reports its result.
        }
        currentScan = scan;
        scanProgress.setVisible(true);
        treeEmpty.setVisible(false);
        fileTree.setRoot(null);
        scanLabel.setText("Scanning " + folder.getFileName() + "…");
        startInBackground(scan);
    }

    /** Every file in the scan as a project-relative path, for "@" suggestions in the editors. */
    private List<String> listRelativePaths(FileNode node) {
        List<String> paths = new ArrayList<>();
        for (FileNode child : node.children()) {
            if (child.directory()) {
                paths.addAll(listRelativePaths(child));
            } else {
                paths.add(contextService.relativePath(projectRoot, child.path()));
            }
        }
        return paths;
    }

    /** (Re)builds the tree from the last scan without the removed files, keeping the user's ticks and open folders. */
    private void showTree(Set<Path> tickedFiles, Set<Path> openFolders) {
        rootItem = createTreeItem(lastScan.getRoot(), openFolders);
        if (rootItem == null) {
            rootItem = new CheckBoxTreeItem<>(lastScan.getRoot());
        }
        rootItem.setExpanded(true);
        tickFiles(rootItem, tickedFiles);
        rootItem.addEventHandler(CheckBoxTreeItem.checkBoxSelectionChangedEvent(), event -> rebuildDelay.playFromStart());
        fileTree.setRoot(rootItem);

        boolean empty = rootItem.getChildren().isEmpty();
        treeEmpty.setVisible(empty);
        fileTree.setVisible(!empty);
        if (lastScan.getTextFiles() == 0) {
            treeEmptyTitle.setText("No text files found");
            treeEmptyText.setText("This folder has no readable text files outside the excluded folders "
                    + "(.git, target, node_modules, .idea and similar).");
        } else if (empty) {
            treeEmptyTitle.setText("Every file was removed from the list");
            treeEmptyText.setText("Nothing was deleted from your disk. Use Restore removed to bring the files back.");
        }
        setFolderControlsEnabled(!empty);
        Ui.show(treeFooter, lastScan.getTextFiles() > 0);
        Ui.show(restoreButton, !removedPaths.isEmpty());
        restoreButton.setText("Restore removed (" + removedPaths.size() + ")");
        describeScan();
        rebuildDelay.playFromStart();
    }

    /** A short summary of the scan for the toolbar, with the full breakdown in its tooltip. */
    private void describeScan() {
        int skipped = lastScan.getBinaryFiles() + lastScan.getLargeFiles() + lastScan.getExports();
        String text = Ui.plural(lastScan.getTextFiles(), "text file");
        if (skipped > 0) {
            text += "  ·  " + Ui.number(skipped) + " skipped";
        }
        if (lastScan.getUnreadableFolders() > 0) {
            text += "  ·  " + Ui.number(lastScan.getUnreadableFolders()) + " unreadable";
        }
        if (!removedPaths.isEmpty()) {
            text += "  ·  " + Ui.number(removedPaths.size()) + " removed";
        }
        scanLabel.setText(text);

        String details = "Skipped automatically:\n" + Ui.plural(lastScan.getBinaryFiles(), "binary file")
                + "\n" + Ui.plural(lastScan.getLargeFiles(), "file") + " over 512 KB"
                + "\n" + Ui.plural(lastScan.getExports(), "earlier Prompt Vault export")
                + "\nFolders such as .git, target, node_modules and .idea are always skipped.";
        if (lastScan.getUnreadableFolders() > 0) {
            details += "\n" + Ui.plural(lastScan.getUnreadableFolders(), "folder") + " could not be read";
        }
        if (lastScan.isTruncated()) {
            details += "\nOnly the first " + Ui.number(ContextService.MAX_FILES) + " files are shown";
        }
        scanLabel.setTooltip(new Tooltip(details));
    }

    /** Returns null for removed items and for folders with nothing left inside them. */
    private CheckBoxTreeItem<FileNode> createTreeItem(FileNode node, Set<Path> openFolders) {
        if (removedPaths.contains(node.path())) {
            return null;
        }
        CheckBoxTreeItem<FileNode> item = new CheckBoxTreeItem<>(node, Ui.icon(node.directory() ? "folder" : "file", 15));
        for (FileNode child : node.children()) {
            CheckBoxTreeItem<FileNode> childItem = createTreeItem(child, openFolders);
            if (childItem != null) {
                item.getChildren().add(childItem);
            }
        }
        if (node.directory() && item.getChildren().isEmpty()) {
            return null;
        }
        item.setExpanded(openFolders.contains(node.path()));
        return item;
    }

    /** Ticks the given files again once the whole tree exists, so the folders' half-ticked state is right. */
    private void tickFiles(TreeItem<FileNode> item, Set<Path> tickedFiles) {
        if (tickedFiles.contains(item.getValue().path())) {
            ((CheckBoxTreeItem<FileNode>) item).setSelected(true);
        }
        for (TreeItem<FileNode> child : item.getChildren()) {
            tickFiles(child, tickedFiles);
        }
    }

    /** Hides files or folders from the list. Nothing on disk is touched. */
    private void removeItems(List<TreeItem<FileNode>> items) {
        int count = 0;
        for (TreeItem<FileNode> item : items) {
            if (item != null && item != rootItem && removedPaths.add(item.getValue().path())) {
                count++;
            }
        }
        if (count > 0) {
            rebuildTreeKeepingState();
            main.showStatus("Removed " + Ui.plural(count, "item") + " from the list");
        }
    }

    @FXML
    private void restoreRemoved() {
        int count = removedPaths.size();
        removedPaths.clear();
        rebuildTreeKeepingState();
        main.showStatus("Restored " + Ui.plural(count, "item"));
    }

    private void rebuildTreeKeepingState() {
        Set<Path> ticked = new HashSet<>();
        for (FileNode file : selectedFiles()) {
            ticked.add(file.path());
        }
        Set<Path> openFolders = new HashSet<>();
        collectOpenFolders(rootItem, openFolders);
        showTree(ticked, openFolders);
    }

    private void collectOpenFolders(TreeItem<FileNode> item, Set<Path> openFolders) {
        if (item.isExpanded()) {
            openFolders.add(item.getValue().path());
        }
        for (TreeItem<FileNode> child : item.getChildren()) {
            collectOpenFolders(child, openFolders);
        }
    }

    private void setFolderControlsEnabled(boolean enabled) {
        selectAllButton.setDisable(!enabled);
        clearButton.setDisable(!enabled);
        copyButton.setDisable(!enabled);
        exportButton.setDisable(!enabled);
    }

    @FXML
    private void selectAll() {
        rootItem.setSelected(true);
    }

    @FXML
    private void clearSelection() {
        rootItem.setSelected(true);   // Selecting then deselecting the root also clears half-ticked folders.
        rootItem.setSelected(false);
    }

    /** Every ticked file (not folder), in tree order. */
    private List<FileNode> selectedFiles() {
        List<FileNode> files = new ArrayList<>();
        if (rootItem != null) {
            collectSelected(rootItem, files);
        }
        return files;
    }

    private void collectSelected(TreeItem<FileNode> item, List<FileNode> files) {
        if (!item.getValue().directory() && ((CheckBoxTreeItem<FileNode>) item).isSelected()) {
            files.add(item.getValue());
        }
        for (TreeItem<FileNode> child : item.getChildren()) {
            collectSelected(child, files);
        }
    }

    private List<Path> selectedPaths() {
        List<Path> paths = new ArrayList<>();
        for (FileNode file : selectedFiles()) {
            paths.add(file.path());
        }
        return paths;
    }

    // ----- Instructions -------------------------------------------------------------------

    /** Fills the instructions with a library prompt, asking first if that would replace the user's own text. */
    private void usePrompt(Prompt prompt, Prompt previous) {
        String current = instructionsArea.getText();
        boolean hasOwnText = !current.isBlank() && !current.equals(insertedPromptContent);
        if (hasOwnText && !ui.confirm("Replace your instructions?",
                "Using “" + prompt.getTitle() + "” will replace the instructions you have written.", "Replace", false)) {
            changingPrompt = true;
            promptBox.setValue(previous);
            changingPrompt = false;
            return;
        }
        insertedPromptContent = prompt.getContent();
        instructionsArea.setText(prompt.getContent());
    }

    @FXML
    private void clearPrompt() {
        changingPrompt = true;
        promptBox.setValue(null);
        changingPrompt = false;
        insertedPromptContent = "";
        instructionsArea.clear();
    }

    // ----- Building, copying and exporting ------------------------------------------------

    /** Builds the document on a background thread and updates the summary and preview. */
    private void rebuild() {
        if (projectRoot == null) {
            updateSummary(null);
            return;
        }
        List<Path> files = selectedPaths();
        String instructions = instructionsArea.getText();
        Path root = projectRoot;
        int thisBuild = ++buildNumber;
        Task<BuildResult> build = new Task<>() {
            @Override
            protected BuildResult call() {
                return contextService.buildMarkdown(root, files, instructions);
            }
        };
        build.setOnSucceeded(event -> {
            if (thisBuild == buildNumber) {
                updateSummary(build.getValue());
            }
        });
        startInBackground(build);
    }

    private void updateSummary(BuildResult result) {
        long totalSize = 0;
        List<FileNode> files = selectedFiles();
        for (FileNode file : files) {
            totalSize += file.size();
        }
        fileCountLabel.setText(Ui.number(files.size()));
        sizeLabel.setText(Ui.fileSize(totalSize));

        String warning = "";
        if (result == null) {
            tokenLabel.setText("~0");
            previewArea.setText(projectRoot == null ? "Choose a project folder to see a preview of the exported document." : "");
        } else {
            tokenLabel.setText("~" + Ui.number(contextService.estimateTokens(result.markdown())));
            String markdown = result.markdown();
            if (markdown.length() > PREVIEW_LIMIT) {
                markdown = markdown.substring(0, PREVIEW_LIMIT)
                        + "\n\n[Preview shortened. The exported file contains the full document.]";
            }
            previewArea.setText(markdown);
            if (!result.skippedFiles().isEmpty()) {
                warning = "Skipped: " + String.join(", ", result.skippedFiles());
            }
        }
        warningLabel.setText(warning);
        Ui.show(warningLabel, !warning.isEmpty());
    }

    /**
     * Builds the final document from the files on disk now (not from the preview), on a background thread
     * so a large selection does not freeze the window, then hands it to {@code use}.
     */
    private void buildForOutput(Consumer<BuildResult> use) {
        if (selectedFiles().isEmpty()) {
            ui.error("No files selected", "Tick at least one file in the list to include it in the document.");
            return;
        }
        List<Path> files = selectedPaths();
        String instructions = instructionsArea.getText();
        Path root = projectRoot;
        Task<BuildResult> build = new Task<>() {
            @Override
            protected BuildResult call() {
                return contextService.buildMarkdown(root, files, instructions);
            }
        };
        build.setOnSucceeded(event -> {
            setOutputButtonsDisabled(false);
            BuildResult result = build.getValue();
            if (result.includedFiles() == 0) {
                ui.error("No readable files", "None of the selected files could be read. "
                        + String.join(", ", result.skippedFiles()));
            } else {
                use.accept(result);
            }
        });
        build.setOnFailed(event -> {
            setOutputButtonsDisabled(false);
            ui.error("Could not build the document", String.valueOf(build.getException().getMessage()));
        });
        setOutputButtonsDisabled(true);
        startInBackground(build);
    }

    private void setOutputButtonsDisabled(boolean disabled) {
        copyButton.setDisable(disabled);
        exportButton.setDisable(disabled);
    }

    @FXML
    private void copyMarkdown() {
        buildForOutput(result ->
                main.copyToClipboard(result.markdown(), "Copied context for " + Ui.plural(result.includedFiles(), "file")));
    }

    @FXML
    private void exportMarkdown() {
        buildForOutput(this::saveExport);
    }

    private void saveExport(BuildResult result) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export context as Markdown");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Markdown", "*.md"));
        chooser.setInitialDirectory(projectRoot.toFile());
        chooser.setInitialFileName(projectRoot.getFileName() + "-context.md");
        File target = chooser.showSaveDialog(main.getStage());
        if (target == null) {
            return;
        }
        if (!target.getName().toLowerCase().endsWith(".md")) {
            target = new File(target.getParentFile(), target.getName() + ".md");
        }
        try {
            contextService.exportMarkdown(target.toPath(), result.markdown());
            main.showStatus("Exported " + target.getName());
        } catch (IOException | SecurityException e) {
            ui.error("Could not export the file", e.getMessage());
        }
    }

    /** Runs a task on a background thread that stops when the app closes. */
    private void startInBackground(Task<?> task) {
        Thread thread = new Thread(task, "context-builder");
        thread.setDaemon(true);
        thread.start();
    }
}
