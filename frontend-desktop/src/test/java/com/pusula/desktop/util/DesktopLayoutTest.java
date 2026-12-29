package com.pusula.desktop.util;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "DESKTOP_UI_TEST", matches = "true")
class DesktopLayoutTest {
    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            // The network and support UI suites share the same toolkit.
        }
    }

    @Test
    void smallFormsKeepActionsVisibleInBothThemes() throws Exception {
        onFxThread(() -> {
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
            for (boolean dark : new boolean[]{false, true}) {
                Parent form = assertDoesNotThrow(() -> FXMLLoader.<Parent>load(
                        getClass().getResource("/view/customer_dialog.fxml"), bundle));
                Scene scene = ThemeHelper.createDialogScene(form, 520, 340);
                ThemeHelper.toggleDarkClass(scene.getRoot(), dark);
                var shell = assertInstanceOf(BorderPane.class, scene.getRoot());
                shell.applyCss();
                shell.layout();
                assertEquals(dark, shell.getStyleClass().contains("dark-theme"));
                var bar = shell.getBottom();
                assertTrue(bar.getStyleClass().contains("dialog-action-bar"));
                assertTrue(bar.getBoundsInParent().getMaxY() <= scene.getHeight());
                assertTrue(bar.getBoundsInParent().getHeight() >= 40);
                var save = assertInstanceOf(Button.class, shell.lookup(".btn-success"));
                assertTrue(save.isDefaultButton());
                assertTrue(save.getWidth() >= save.prefWidth(-1) - 1);
            }
        });
    }

    @Test
    void tablesCanScrollWhenColumnsCannotFitAndExpandAfterResizing() throws Exception {
        onFxThread(() -> {
            var table = new TableView<String>();
            for (int i = 0; i < 6; i++) {
                var column = new TableColumn<String, String>();
                column.setMinWidth(130);
                table.getColumns().add(column);
            }
            TableUiHelper.fitColumnsWhenPossible(table);
            table.resize(1240, 400);
            assertSame(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS, table.getColumnResizePolicy());
            table.resize(610, 400);
            assertSame(TableView.UNCONSTRAINED_RESIZE_POLICY, table.getColumnResizePolicy());
            table.resize(1200, 400);
            assertSame(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS, table.getColumnResizePolicy());
        });
    }

    private static void onFxThread(Runnable action) throws Exception {
        var task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
