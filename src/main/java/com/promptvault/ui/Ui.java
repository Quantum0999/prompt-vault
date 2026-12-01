package com.promptvault.ui;

import com.promptvault.database.DatabaseManager;
import com.promptvault.service.PromptService;
import com.promptvault.service.PromptService.DiffLine;
import com.promptvault.service.PromptService.Suggestion;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javafx.animation.FadeTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Transform;
import javafx.stage.Popup;
import javafx.stage.Stage;

/**
 * Shared user-interface code, used by every screen:
 *   - the light/dark theme and the themed dialogs (one Ui object, created in Main);
 *   - static helpers for icons, list rows, the +/− comparison view and formatting dates and numbers;
 *   - SuggestionPopup, the autocomplete list shown while writing a prompt.
 */
public class Ui {

    private final DatabaseManager database;
    private final Stage stage;
    private boolean dark;

    public Ui(DatabaseManager database, Stage stage) {
        this.database = database;
        this.stage = stage;
        this.dark = "DARK".equals(database.getSetting("theme", "LIGHT"));
    }

    // ----- Theme ------------------------------------------------------------------------------
    // styles.css defines every colour twice: once for light, and again under the "dark" style class.
    // Switching the theme only adds or removes that class on the window's root.

    public boolean isDark() {
        return dark;
    }

    /** Gives a window or dialog the stylesheet and the current theme. */
    public void style(Parent root) {
        root.getStylesheets().setAll(Ui.class.getResource("/styles.css").toExternalForm());
        root.getStyleClass().remove("dark");
        if (dark) {
            root.getStyleClass().add("dark");
        }
    }

    /** Changes the theme with a short cross-fade, and remembers the choice in the database. */
    public void setDark(boolean dark) {
        if (dark == this.dark) {
            return;
        }
        this.dark = dark;
        database.saveSetting("theme", dark ? "DARK" : "LIGHT");
        Scene scene = stage.getScene();
        StackPane root = (StackPane) scene.getRoot();

        // Take a sharp picture of the old theme, lay it on top, switch underneath, then fade the picture out.
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setTransform(Transform.scale(stage.getOutputScaleX(), stage.getOutputScaleY()));
        ImageView overlay = new ImageView(root.snapshot(parameters, null));
        overlay.setFitWidth(root.getWidth());
        overlay.setFitHeight(root.getHeight());
        overlay.setMouseTransparent(true);
        overlay.setManaged(false);
        root.getChildren().add(overlay);
        style(root);

        FadeTransition fade = new FadeTransition(javafx.util.Duration.millis(220), overlay);
        fade.setToValue(0);
        fade.setOnFinished(event -> root.getChildren().remove(overlay));
        fade.play();
    }

    // ----- Dialogs ----------------------------------------------------------------------------

    /** Asks the user to confirm an action. Returns true only if they pressed the confirm button. */
    public boolean confirm(String title, String message, String confirmLabel, boolean destructive) {
        ButtonType confirmButton = new ButtonType(confirmLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = createAlert(title, message, confirmButton, cancelButton);
        Button confirm = (Button) alert.getDialogPane().lookupButton(confirmButton);
        confirm.getStyleClass().add(destructive ? "danger" : "primary");
        confirm.setDefaultButton(!destructive);
        // For a destructive action, pressing Enter cancels instead of confirming.
        ((Button) alert.getDialogPane().lookupButton(cancelButton)).setDefaultButton(destructive);
        return alert.showAndWait().orElse(cancelButton) == confirmButton;
    }

    public void error(String title, String message) {
        showMessage(title, message, "dialog-error");
    }

    public void info(String title, String message) {
        showMessage(title, message, "dialog-info");
    }

    private void showMessage(String title, String message, String styleClass) {
        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        Alert alert = createAlert(title, message, okButton);
        alert.getDialogPane().getStyleClass().add(styleClass);
        alert.getDialogPane().lookupButton(okButton).getStyleClass().add("primary");
        alert.showAndWait();
    }

    private Alert createAlert(String title, String message, ButtonType... buttons) {
        Alert alert = new Alert(Alert.AlertType.NONE, "", buttons);
        alert.initOwner(stage);
        alert.setTitle("Prompt Vault");
        alert.setHeaderText(null);
        alert.setGraphic(null);
        Label titleLabel = label(title, "dialog-title");
        Label messageLabel = label(message, "dialog-message");
        titleLabel.setWrapText(true);
        messageLabel.setWrapText(true);
        VBox content = new VBox(8, titleLabel, messageLabel);
        content.setPrefWidth(380);
        alert.getDialogPane().setContent(content);
        style(alert.getDialogPane());
        return alert;
    }

    // ----- Icons and small layout helpers -----------------------------------------------------

    /** Line icons drawn on a 24 x 24 grid as SVG paths. Their colour comes from the stylesheet. */
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("overview", "M4 4h6v6H4z M14 4h6v6h-6z M4 14h6v6H4z M14 14h6v6h-6z"),
            Map.entry("library", "M6 3h9l4 4v14H6z M15 3v4h4 M9 12h7 M9 16h5"),
            Map.entry("history", "M3 12a9 9 0 1 0 9-9a9.75 9.75 0 0 0-6.74 2.74L3 8 M3 3v5h5 M12 7v5l4 2"),
            Map.entry("context", "M12 3L3 7.5l9 4.5 9-4.5z M3 12l9 4.5 9-4.5 M3 16.5l9 4.5 9-4.5"),
            Map.entry("agents", "M4 12a8 8 0 0 1 13.7-5.7L20 8 M20 3v5h-5 M20 12a8 8 0 0 1-13.7 5.7L4 16 M4 21v-5h5"),
            Map.entry("settings", "M4 7h9 M17 7h3 M4 17h3 M11 17h9 M15 5v4 M9 15v4"),
            Map.entry("sun", "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z M12 2v2 M12 20v2 M4.9 4.9l1.4 1.4 M17.7 17.7l1.4 1.4 "
                    + "M2 12h2 M20 12h2 M4.9 19.1l1.4-1.4 M17.7 6.3l1.4-1.4"),
            Map.entry("moon", "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"),
            Map.entry("plus", "M12 5v14 M5 12h14"),
            Map.entry("copy", "M9 9h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V10a1 1 0 0 1 1-1z "
                    + "M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"),
            Map.entry("trash", "M4 6h16 M9 6V4h6v2 M6 6l1 14h10l1-14 M10 10v6 M14 10v6"),
            Map.entry("star", "M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6.1L12 16.8l-5.4 2.9 1.1-6.1-4.5-4.2 6.1-.8z"),
            Map.entry("search", "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14z M20 20l-4-4"),
            Map.entry("folder", "M3 7a1 1 0 0 1 1-1h5l2 2h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z"),
            Map.entry("file", "M6 3h8l4 4v14H6z M14 3v4h4"),
            Map.entry("restore", "M3 12a9 9 0 1 0 3-6.7L3 8 M3 3v5h5"),
            Map.entry("export", "M12 3v12 M7 10l5 5 5-5 M5 20h14"),
            Map.entry("check", "M5 12.5l4.5 4.5L19 7.5"),
            Map.entry("close", "M6 6l12 12 M18 6L6 18"),
            Map.entry("arrow", "M5 12h14 M13 6l6 6-6 6"));

    /** Creates an icon of the given size in pixels. */
    public static StackPane icon(String name, double size) {
        SVGPath path = new SVGPath();
        path.setContent(ICONS.getOrDefault(name, ""));
        path.getStyleClass().add("icon");
        path.setScaleX(size / 24.0);
        path.setScaleY(size / 24.0);
        // The Group makes the layout use the scaled size; the StackPane gives a fixed square.
        StackPane box = new StackPane(new Group(path));
        box.getStyleClass().addAll("icon-box", "icon-" + name);
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        return box;
    }

    /** Puts an icon on a button and, if a tooltip text is given, a tooltip. */
    public static void decorate(ButtonBase button, String iconName, double size, String tooltip) {
        button.setGraphic(icon(iconName, size));
        if (tooltip != null) {
            button.setTooltip(new Tooltip(tooltip));
        }
    }

    /** Shows or hides a node. A hidden node also gives up its space in the layout. */
    public static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    public static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setMinWidth(0);
        return label;
    }

    /**
     * Tells a list how to draw each row: {@code render} turns one item into the row's content.
     * All lists in the app use this, so no screen needs its own list-cell class.
     */
    public static <T> void setRows(ListView<T> list, String cellStyle, Function<T, Node> render) {
        list.setCellFactory(view -> new ListCell<>() {
            {
                getStyleClass().add(cellStyle);
                setPrefWidth(0);   // Lets long text shorten with "…" instead of widening the list.
            }

            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : render.apply(item));
            }
        });
    }

    /**
     * Shows a line-by-line comparison in a list, like a code review tool: old and new line numbers,
     * a +/− marker, and green or red rows. Used by Version History and Agent Files.
     */
    public static void setDiffRows(ListView<DiffLine> list) {
        list.setCellFactory(view -> new ListCell<>() {
            {
                getStyleClass().add("diff-cell");
                setPrefWidth(0);
            }

            @Override
            protected void updateItem(DiffLine line, boolean empty) {
                super.updateItem(line, empty);
                getStyleClass().removeAll("diff-added", "diff-removed");
                if (empty || line == null) {
                    setGraphic(null);
                    return;
                }
                if (line.type() != ' ') {
                    getStyleClass().add(line.type() == '+' ? "diff-added" : "diff-removed");
                }
                Label oldNumber = label(line.oldNumber() == 0 ? "" : String.valueOf(line.oldNumber()), "diff-gutter");
                Label newNumber = label(line.newNumber() == 0 ? "" : String.valueOf(line.newNumber()), "diff-gutter");
                Label marker = label(line.type() == '+' ? "+" : line.type() == '-' ? "−" : "", "diff-marker");
                Label text = label(line.text().isEmpty() ? " " : line.text(), "diff-text");   // " " keeps blank lines tall
                text.setWrapText(true);
                text.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(text, Priority.ALWAYS);
                setGraphic(new HBox(oldNumber, newNumber, marker, text));
            }
        });
    }

    // ----- Formatting -------------------------------------------------------------------------

    public static String dateTime(LocalDateTime time) {
        return time == null ? "" : time.format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"));
    }

    /** "Just now", "5 min ago", "3 h ago", "Yesterday", "4 days ago", then a plain date. */
    public static String relative(LocalDateTime time) {
        if (time == null) {
            return "";
        }
        Duration age = Duration.between(time, LocalDateTime.now());
        if (age.toMinutes() < 1) {
            return "Just now";
        } else if (age.toMinutes() < 60) {
            return age.toMinutes() + " min ago";
        } else if (age.toHours() < 24) {
            return age.toHours() + " h ago";
        } else if (age.toDays() == 1) {
            return "Yesterday";
        } else if (age.toDays() < 7) {
            return age.toDays() + " days ago";
        }
        return time.format(DateTimeFormatter.ofPattern("d MMM yyyy"));
    }

    public static String fileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }

    public static String number(long value) {
        return String.format("%,d", value);
    }

    /** "1 prompt", "3 prompts". */
    public static String plural(long count, String word) {
        return number(count) + " " + word + (count == 1 ? "" : "s");
    }

    // ----- Suggestions ------------------------------------------------------------------------

    /**
     * Shows autocomplete suggestions under the caret of a text area, like classic IDE autocomplete.
     * Opens by itself after 3 letters (or straight away after / or @), or with Ctrl+Space.
     * Up/Down choose, Tab accepts, Escape closes. Enter accepts only once a suggestion was chosen with
     * the arrow keys (or the list was opened with Ctrl+Space); otherwise it starts a new line as usual.
     */
    public static class SuggestionPopup {

        private static final double ROW_HEIGHT = 30;

        private final TextArea area;
        private final PromptService service;
        private final Popup popup = new Popup();
        private final ListView<Suggestion> list = new ListView<>();
        /** True while a suggestion is being inserted, so that text change does not reopen the popup. */
        private boolean inserting;
        /** True once the user deliberately picks from the list, so Enter accepts instead of starting a new line. */
        private boolean chosen;

        public SuggestionPopup(TextArea area, PromptService service) {
            this.area = area;
            this.service = service;

            setRows(list, "suggestion-cell", suggestion -> {
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                HBox row = new HBox(12, label(suggestion.label(), "suggestion-label"), spacer,
                        label(suggestion.detail(), "suggestion-detail"));
                row.getStyleClass().add("suggestion-row");
                return row;
            });
            list.getStyleClass().add("suggestion-list");
            list.setFixedCellSize(ROW_HEIGHT);
            list.setPrefWidth(340);
            list.setOnMouseClicked(event -> accept());
            VBox box = new VBox(list);
            box.getStyleClass().add("suggestion-popup");
            popup.getContent().add(box);
            popup.setAutoHide(true);

            area.textProperty().addListener((observable, oldText, newText) -> {
                if (!inserting && area.isFocused()) {
                    update(false);
                }
            });
            // While a popup is open, JavaFX sends key presses to the popup window instead of the text area,
            // so the keys that control the list are handled in both places.
            area.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
            popup.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
            area.focusedProperty().addListener((observable, wasFocused, focused) -> {
                if (!focused) {
                    popup.hide();
                }
            });
        }

        private void handleKey(KeyEvent event) {
            int selected = list.getSelectionModel().getSelectedIndex();
            if (event.getCode() == KeyCode.SPACE && event.isControlDown()) {
                update(true);
            } else if (!popup.isShowing()) {
                return;   // Not consumed: the key types normally.
            } else if (event.getCode() == KeyCode.DOWN) {
                list.getSelectionModel().select(Math.min(selected + 1, list.getItems().size() - 1));
                chosen = true;
            } else if (event.getCode() == KeyCode.UP) {
                list.getSelectionModel().select(Math.max(selected - 1, 0));
                chosen = true;
            } else if (event.getCode() == KeyCode.TAB || (event.getCode() == KeyCode.ENTER && chosen)) {
                accept();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                popup.hide();
            } else {
                if (event.getCode() == KeyCode.ENTER) {
                    popup.hide();   // Not consumed: Enter starts a new line.
                }
                return;   // Other keys type normally; the text listener refreshes the suggestions.
            }
            event.consume();
        }

        /** Works out the word before the caret and shows matching suggestions, or hides the popup. */
        private void update(boolean forced) {
            String token = PromptService.currentToken(area.getText(), area.getCaretPosition());
            List<Suggestion> suggestions = token.isEmpty() || (!forced && !PromptService.shouldTrigger(token))
                    ? List.of() : service.suggest(token, 6);
            if (suggestions.isEmpty()) {
                popup.hide();
                return;
            }
            list.getItems().setAll(suggestions);
            list.getSelectionModel().select(0);
            chosen = forced;
            list.setPrefHeight(suggestions.size() * ROW_HEIGHT + 2);

            Point2D caret = caretOnScreen();
            if (popup.isShowing()) {
                popup.setX(caret.getX());
                popup.setY(caret.getY());
                return;
            }
            // The popup is a separate window, so give it the app's stylesheet and the current theme.
            Parent popupRoot = popup.getScene().getRoot();
            popupRoot.getStylesheets().setAll(area.getScene().getRoot().getStylesheets());
            popupRoot.getStyleClass().remove("dark");
            if (area.getScene().getRoot().getStyleClass().contains("dark")) {
                popupRoot.getStyleClass().add("dark");
            }
            popupRoot.setStyle("-fx-background-color: transparent;");
            popup.show(area, caret.getX(), caret.getY());
        }

        /** Screen position just below the caret. Falls back to the top-left of the text area. */
        private Point2D caretOnScreen() {
            if (area.getInputMethodRequests() != null) {
                Point2D location = area.getInputMethodRequests().getTextLocation(0);
                if (location != null) {
                    return new Point2D(location.getX() - 8, location.getY() + 4);
                }
            }
            Bounds bounds = area.localToScreen(area.getBoundsInLocal());
            return new Point2D(bounds.getMinX() + 16, bounds.getMinY() + 32);
        }

        /** Replaces the word before the caret with the chosen suggestion. */
        private void accept() {
            Suggestion suggestion = list.getSelectionModel().getSelectedItem();
            if (suggestion == null) {
                return;
            }
            int caret = area.getCaretPosition();
            String token = PromptService.currentToken(area.getText(), caret);
            inserting = true;
            area.replaceText(caret - token.length(), caret, suggestion.insertText());
            inserting = false;
            popup.hide();
        }
    }
}
