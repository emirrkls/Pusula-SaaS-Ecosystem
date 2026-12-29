package com.pusula.desktop.util;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.PauseTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Popup;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignH;
import org.kordamp.ikonli.materialdesign2.MaterialDesignI;
import org.kordamp.ikonli.materialdesign2.MaterialDesignL;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Central, branded feedback system for every desktop workflow. */
public final class NotificationService {
    private static final double MIN_DIALOG_WIDTH = 360;
    private static final double PREFERRED_DIALOG_WIDTH = 488;

    public enum Kind { SUCCESS, INFO, WARNING, ERROR }

    private static final Map<Window, List<Popup>> ACTIVE_TOASTS = new WeakHashMap<>();

    private NotificationService() {}

    public static void toast(Window owner, Kind kind, String title, String message) {
        runOnFxThread(() -> showToast(resolveOwner(owner), kind, title, message));
    }

    public static void modal(Window owner, Kind kind, String title, String message) {
        runOnFxThread(() -> showModal(resolveOwner(owner), kind, title, message, false, null));
    }

    public static boolean confirm(Window owner, String title, String message) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Onay penceresi JavaFX uygulama iş parçacığında açılmalıdır.");
        }
        return showModal(resolveOwner(owner), Kind.INFO, title, message, true, null);
    }

    public static Optional<String> promptSecret(Window owner, String title, String message) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Şifre penceresi JavaFX uygulama iş parçacığında açılmalıdır.");
        }
        PasswordField password = new PasswordField();
        password.setPromptText("Şifre");
        password.setAccessibleText("Şifre");
        password.getStyleClass().add("feedback-modal-field");
        boolean submitted = showModal(resolveOwner(owner), Kind.INFO, title, message, false, password);
        return submitted ? Optional.of(password.getText()) : Optional.empty();
    }

    /** Titles, messages and the optional password field share one keyboard and layout contract. */
    private static boolean showModal(Window owner, Kind kind, String title, String message,
                                     boolean confirmation, PasswordField password) {
        String displayMessage = kind == Kind.ERROR ? ApiErrorHelper.userFacing(message) : safe(message);
        String destructiveLabel = confirmation ? destructiveAction(title) : null;
        boolean destructive = destructiveLabel != null;
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initModality(owner == null ? Modality.APPLICATION_MODAL : Modality.WINDOW_MODAL);
        if (owner != null) stage.initOwner(owner);
        StageHelper.setIcon(stage);
        stage.setTitle(safe(title));
        stage.setResizable(false);

        Ikon symbol = iconFor(kind);
        if (password != null) symbol = MaterialDesignL.LOCK_OUTLINE;
        if (confirmation) symbol = MaterialDesignH.HELP_CIRCLE_OUTLINE;
        if (destructive) symbol = "Sil".equals(destructiveLabel)
                ? MaterialDesignD.DELETE_OUTLINE : MaterialDesignA.ALERT_OUTLINE;
        StackPane icon = feedbackIcon(destructive ? Kind.ERROR : kind, symbol, false);
        Label heading = wrappedLabel(title, "feedback-modal-title");
        HBox.setHgrow(heading, Priority.ALWAYS);
        Button close = new Button(null, FontIcon.of(MaterialDesignC.CLOSE, 18));
        close.getStyleClass().add("feedback-modal-close");
        close.setAccessibleText("Pencereyi kapat");
        close.setFocusTraversable(false);
        close.setOnAction(event -> stage.close());
        HBox header = new HBox(14, icon, heading, close);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(14, header);
        content.getStyleClass().add("feedback-modal-content");
        if (!displayMessage.isBlank()) content.getChildren().add(messageViewport(displayMessage));
        if (password != null) content.getChildren().add(password);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().add("feedback-modal-actions");
        Button cancel = actionButton("Vazgeç", "button-secondary");
        if (confirmation || password != null) {
            cancel.setCancelButton(true);
            cancel.setDefaultButton(destructive);
            cancel.setOnAction(event -> stage.close());
            actions.getChildren().add(cancel);
        }
        AtomicBoolean submitted = new AtomicBoolean(false);
        String submitLabel = confirmation ? "Onayla" : password != null ? "Devam et" : "Tamam";
        Button submit = actionButton(destructive ? destructiveLabel : submitLabel,
                destructive ? "button-danger" : "button-primary");
        submit.setDefaultButton(!destructive);
        if (password != null) submit.disableProperty().bind(password.textProperty().isEmpty());
        submit.setOnAction(event -> {
            submitted.set(true);
            stage.close();
        });
        actions.getChildren().add(submit);

        VBox card = new VBox(content, actions);
        card.getStyleClass().add("feedback-modal-card");
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        card.setPrefWidth(PREFERRED_DIALOG_WIDTH);
        StackPane root = new StackPane(card);
        root.getStyleClass().add("feedback-modal-stage");
        ThemeHelper.toggleDarkClass(root, ThemeHelper.isDarkMode());
        Scene scene = new Scene(root, Color.TRANSPARENT);
        ThemeHelper.ensureStylesheets(scene);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
                event.consume();
            }
        });
        stage.setScene(scene);
        fitModalToScreen(stage, owner, card);
        Node initialFocus = password != null ? password : destructive ? cancel : submit;
        stage.setOnShown(event -> {
            initialFocus.requestFocus();
            AnimationHelper.fadeIn(card, 145);
            TranslateTransition reveal = new TranslateTransition(Duration.millis(165), card);
            reveal.setFromY(6);
            reveal.setToY(0);
            reveal.setInterpolator(Interpolator.EASE_OUT);
            reveal.play();
        });
        stage.showAndWait();
        return submitted.get();
    }

    // Turkish case folding keeps “İptal” recognizable. Whole words keep “Tahsilat” neutral.
    static String destructiveAction(String title) {
        String words = " " + safe(title).toLowerCase(Locale.forLanguageTag("tr-TR"))
                .replaceAll("[^\\p{L}]+", " ") + " ";
        if (words.contains(" sil ")) return "Sil";
        if (words.contains(" iptal ")) return "İptal et";
        if (words.contains(" kaldır ")) return "Kaldır";
        if (words.contains(" geri al ")) return "Geri al";
        if (words.contains(" geri çek ")) return "Geri çek";
        if (words.contains(" reddet ")) return "Reddet";
        return null;
    }

    private static Label wrappedLabel(String text, String styleClass) {
        Label label = new Label(safe(text));
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.setTextOverrun(OverrunStyle.CLIP);
        return label;
    }

    private static ScrollPane messageViewport(String message) {
        Label body = wrappedLabel(message, "feedback-modal-message");
        // ScrollPane normally measures an unconstrained label as a single line.
        // Measure at the available width so wrapping determines the card height.
        ScrollPane viewport = new ScrollPane(body) {
            @Override public Orientation getContentBias() { return Orientation.HORIZONTAL; }
            @Override protected double computePrefHeight(double width) {
                return Math.min(240, body.prefHeight(width > 0 ? width : MIN_DIALOG_WIDTH));
            }
        };
        viewport.setFitToWidth(true);
        viewport.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        viewport.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        viewport.setMinHeight(0);
        viewport.getStyleClass().add("feedback-modal-scroll");
        return viewport;
    }

    private static StackPane feedbackIcon(Kind kind, Ikon symbol, boolean toast) {
        StackPane tile = new StackPane(FontIcon.of(symbol, toast ? 20 : 24));
        tile.getStyleClass().addAll(toast ? "toast-icon" : "feedback-modal-icon",
                "feedback-icon-" + kind.name().toLowerCase(Locale.ROOT));
        return tile;
    }

    private static Button actionButton(String text, String styleClass) {
        Button button = new Button(text);
        button.getStyleClass().add(styleClass);
        button.setMinWidth(112);
        button.setMinHeight(40);
        button.setTextOverrun(OverrunStyle.CLIP);
        button.setWrapText(false);
        String accessible = switch (text) {
            case "Onayla" -> "İşlemi onayla";
            case "Vazgeç" -> "İşlemden vazgeç";
            default -> text;
        };
        button.setAccessibleText(accessible);
        return button;
    }

    /** Cover only the visible client area. Small or absent owners get a free-standing card. */
    private static void fitModalToScreen(Stage stage, Window owner, VBox card) {
        Rectangle2D bounds = owner == null ? Screen.getPrimary().getVisualBounds() : boundsFor(owner);
        Scene ownerScene = owner == null ? null : owner.getScene();
        if (ownerScene != null && owner.isShowing()) {
            double x = owner.getX() + ownerScene.getX();
            double y = owner.getY() + ownerScene.getY();
            double left = Math.max(x, bounds.getMinX());
            double top = Math.max(y, bounds.getMinY());
            double width = Math.min(x + ownerScene.getWidth(), bounds.getMaxX()) - left;
            double height = Math.min(y + ownerScene.getHeight(), bounds.getMaxY()) - top;
            if (width >= MIN_DIALOG_WIDTH + 48 && height >= 320) {
                card.setPrefWidth(Math.min(PREFERRED_DIALOG_WIDTH, width - 48));
                card.getParent().getStyleClass().add("feedback-backdrop");
                stage.setX(left);
                stage.setY(top);
                stage.setWidth(width);
                stage.setHeight(height);
                return;
            }
        }
        stage.sizeToScene();
        stage.setWidth(Math.min(bounds.getWidth(), PREFERRED_DIALOG_WIDTH + 48));
        double centerX = owner == null ? bounds.getMinX() + bounds.getWidth() / 2 : owner.getX() + owner.getWidth() / 2;
        double centerY = owner == null ? bounds.getMinY() + bounds.getHeight() / 2 : owner.getY() + owner.getHeight() / 2;
        stage.addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWN, event -> {
            stage.setHeight(Math.min(stage.getHeight(), bounds.getHeight()));
            stage.setX(Math.clamp(centerX - stage.getWidth() / 2, bounds.getMinX(), bounds.getMaxX() - stage.getWidth()));
            stage.setY(Math.clamp(centerY - stage.getHeight() / 2, bounds.getMinY(), bounds.getMaxY() - stage.getHeight()));
        });
    }

    private static Rectangle2D boundsFor(Window window) {
        List<Screen> screens = Screen.getScreensForRectangle(
                window.getX(), window.getY(), Math.max(window.getWidth(), 1), Math.max(window.getHeight(), 1));
        return (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
    }

    private static void showToast(Window owner, Kind kind, String title, String message) {
        if (owner == null || !owner.isShowing()) return;

        StackPane icon = feedbackIcon(kind, iconFor(kind), true);
        Label heading = wrappedLabel(title, "toast-title");
        Label body = wrappedLabel(message, "toast-message");
        body.setMaxWidth(340);
        VBox copy = new VBox(3, heading);
        if (!body.getText().isBlank()) copy.getChildren().add(body);
        copy.setMinWidth(0);
        copy.setMaxWidth(Double.MAX_VALUE);
        HBox card = new HBox(12, icon, copy);
        HBox.setHgrow(copy, Priority.ALWAYS);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().addAll("root", "toast-card", "toast-" + kind.name().toLowerCase(Locale.ROOT));
        ThemeHelper.addStylesheets(card.getStylesheets());
        ThemeHelper.toggleDarkClass(card, ThemeHelper.isDarkMode());

        Popup popup = new Popup();
        popup.setAutoFix(true);
        popup.setAutoHide(false);
        popup.getContent().add(card);
        card.applyCss();
        card.autosize();

        List<Popup> active = ACTIVE_TOASTS.computeIfAbsent(owner, ignored -> new ArrayList<>());
        active.removeIf(existing -> !existing.isShowing());
        double targetWidth = Math.max(300, Math.min(420, owner.getWidth() - 48));
        card.setPrefWidth(targetWidth);
        double x = owner.getX() + owner.getWidth() - targetWidth - 24;
        double y = owner.getY() + 74 + active.stream().mapToDouble(item -> item.getHeight() + 8).sum();
        popup.show(owner, Math.max(owner.getX() + 16, x), y);
        active.add(popup);
        AnimationHelper.fadeIn(card, 160);

        PauseTransition visible = new PauseTransition(Duration.seconds(kind == Kind.ERROR ? 6 : 4));
        card.setOnMouseEntered(event -> visible.pause());
        card.setOnMouseExited(event -> visible.play());
        popup.setOnHidden(event -> {
            visible.stop();
            active.remove(popup);
            double nextY = owner.getY() + 74;
            for (Popup item : active) {
                item.setY(nextY);
                nextY += item.getHeight() + 8;
            }
        });
        visible.setOnFinished(event -> {
            FadeTransition fadeOut = new FadeTransition(Duration.millis(220), card);
            fadeOut.setToValue(0);
            fadeOut.setOnFinished(done -> popup.hide());
            fadeOut.play();
        });
        visible.play();
    }

    private static Window resolveOwner(Window requested) {
        if (requested != null) return requested;
        return Window.getWindows().stream()
                .filter(Window::isShowing)
                .filter(Window::isFocused)
                .findFirst()
                .orElseGet(() -> Window.getWindows().stream().filter(Window::isShowing).findFirst().orElse(null));
    }

    private static Ikon iconFor(Kind kind) {
        return switch (kind) {
            case SUCCESS -> MaterialDesignC.CHECK_CIRCLE_OUTLINE;
            case INFO -> MaterialDesignI.INFORMATION_OUTLINE;
            case WARNING -> MaterialDesignA.ALERT_OUTLINE;
            case ERROR -> MaterialDesignA.ALERT_CIRCLE_OUTLINE;
        };
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static void runOnFxThread(Runnable action) {
        if (Platform.isFxApplicationThread()) action.run();
        else Platform.runLater(action);
    }
}
