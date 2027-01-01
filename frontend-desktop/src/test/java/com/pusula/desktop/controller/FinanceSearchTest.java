package com.pusula.desktop.controller;

import com.pusula.desktop.dto.AccountPartyDTO;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class FinanceSearchTest {
    @Test
    void findsCardByTurkishNamesContactTaxIdOrFormattedPhone() {
        var card = AccountPartyDTO.builder().displayName("Işık Soğutma").legalName("İzmir İklim A.Ş.")
                .contactPerson("Çağrı Öztürk").taxNumber("1234567890").phone("+90 (532) 123 45 67").build();
        for (String input : List.of("ISIK", "  işik   SOGUTMA ", "izmir iklim", "cagri ozturk",
                                    "05321234567", "532 123", "0090 532 123 45 67", "1234567890")) {
            assertTrue(new FinanceSearch(input).matchesCard(card), input);
        }
        assertTrue(new FinanceSearch("+90 532").matchesPhone("0532 123 45 67"));
        assertTrue(new FinanceSearch("0532123456").matchesPhone("532 123 45 67"));
        assertFalse(new FinanceSearch("başka 532").matchesCard(card));
        assertFalse(new FinanceSearch("firma").matchesCard(new AccountPartyDTO()));
        assertTrue(new FinanceSearch("  ").matchesCard(new AccountPartyDTO()));
    }

    private static void runFx(Runnable action) throws Exception {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            // Other UI tests share the JavaFX toolkit.
        }
        var task = new FutureTask<Void>(action, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "DESKTOP_UI_TEST", matches = "true")
    void accountPartySelectionTracksVisibleCardsWhenTypingBeforeLoad() throws Exception {
        runFx(() -> {
            var table = new TableView<AccountPartyDTO>();
            var cards = FXCollections.<AccountPartyDTO>observableArrayList();
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"));
            var pane = FinanceController.accountPartyList(table, cards, new Button(), bundle);
            var field = (TextField) pane.lookup("#accountPartySearchField");
            field.setText("izmir");
            var first = AccountPartyDTO.builder().displayName("İzmir Teknik").build();
            var second = AccountPartyDTO.builder().displayName("Aydın").contactPerson("Şener").build();
            cards.setAll(first, second);
            assertEquals(List.of(first), table.getItems());
            field.clear();
            table.getSelectionModel().select(second);
            field.setText("sener");
            assertSame(second, table.getSelectionModel().getSelectedItem());
            field.setText("izmir");
            assertNull(table.getSelectionModel().getSelectedItem());
            assertEquals(2, cards.size());
        });
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "DESKTOP_UI_TEST", matches = "true")
    void liveSearchRetainsStatusAndSortAcrossReloadAndClear() throws Exception {
        runFx(() -> {
            var rows = FXCollections.observableArrayList("Zirve", "Ada", "Akyazı");
            var table = new TableView<String>();
            var name = new TableColumn<String, String>();
            name.setCellValueFactory(row -> new SimpleStringProperty(row.getValue()));
            table.getColumns().add(name);
            var empty = new Label("Kayıt yok");
            table.setPlaceholder(empty);
            var field = new TextField();
            var clear = new Button();
            var onlyOpen = new SimpleBooleanProperty(false);
            FinanceSearch.bind(table, rows, field, clear, (search, row) ->
                    (!onlyOpen.get() || !row.equals("Ada")) && search.matches(row), onlyOpen);
            table.getSortOrder().add(name);
            field.setText("a");
            assertEquals(List.of("Ada", "Akyazı"), table.getItems());
            onlyOpen.set(true);
            assertEquals(List.of("Akyazı"), table.getItems());
            rows.setAll("Zirve", "Ada", "Beta", "Alfa");
            assertEquals(List.of("Alfa", "Beta"), table.getItems());
            field.setText("bulunamadı");
            assertTrue(table.getItems().isEmpty());
            assertNotSame(empty, table.getPlaceholder());
            clear.fire();
            assertEquals(List.of("Alfa", "Beta", "Zirve"), table.getItems());
            assertSame(empty, table.getPlaceholder());
            assertEquals(4, rows.size());
        });
    }
}
