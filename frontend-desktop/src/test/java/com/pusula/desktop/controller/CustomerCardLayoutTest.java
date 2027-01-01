package com.pusula.desktop.controller;

import com.google.gson.JsonParser;
import com.pusula.desktop.api.MaintenanceApi.Unit;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.util.SessionManager;
import com.pusula.desktop.util.ThemeHelper;
import com.pusula.desktop.util.UTF8Control;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "DESKTOP_UI_TEST", matches = "true")
class CustomerCardLayoutTest {
    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyStarted) {
            // The other desktop tests also start the JavaFX toolkit.
        }
    }

    @Test
    void historyUsesRemainingSpaceAndScrollsToLastRecordWithoutMovingFooter() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
            try {
                for (boolean admin : new boolean[]{true, false}) {
                    SessionManager.setSession("fixture", "Test", admin ? "COMPANY_ADMIN" : "TECHNICIAN", 1L);
                    double previous = 0;
                    for (int[] size : new int[][]{{738, 500}, {1120, 780}}) {
                        var loader = new FXMLLoader(getClass().getResource("/view/customer_detail.fxml"), bundle);
                        BorderPane card = loader.load();
                        var scene = ThemeHelper.createDialogScene(card, size[0], size[1]);
                        ThemeHelper.toggleDarkClass(card, size[0] < 800);
                        assertSame(card, scene.getRoot());
                        var fields = loader.getNamespace();
                        var tabs = (TabPane) fields.get("detailTabs");
                        assertSame(fields.get("historyTab"), tabs.getSelectionModel().getSelectedItem());
                        assertEquals(admin, tabs.getTabs().contains(fields.get("consentTab")));
                        var warranties = (VBox) fields.get("warrantyPane");
                        for (int i = 0; i < 40; i++) warranties.getChildren().add(new Label("Garanti " + i));
                        @SuppressWarnings("unchecked")
                        var table = (TableView<ServiceTicketDTO>) fields.get("historyTable");
                        var tickets = new java.util.ArrayList<ServiceTicketDTO>();
                        for (int i = 0; i < 60; i++) {
                            var ticket = new ServiceTicketDTO();
                            ticket.setStatus("COMPLETED");
                            ticket.setDescription("Bakım " + i);
                            tickets.add(ticket);
                        }
                        CustomerDetailController controller = loader.getController();
                        controller.setServiceHistory(tickets);
                        card.applyCss();
                        card.layout();
                        assertTrue(tabs.getTabs().get(0).getText().contains("60"));
                        for (Node n = table.getParent(); n != null; n = n.getParent()) {
                            assertFalse(n instanceof ScrollPane, "The table must not be in another scroll pane");
                        }
                        assertTrue(table.getHeight() >= 190);
                        assertTrue(table.getHeight() > previous + 180);
                        previous = table.getHeight();
                        double footer = card.getBottom().getBoundsInParent().getMinY();
                        assertTrue(card.getBottom().getBoundsInParent().getMaxY() <= size[1] + 1);
                        assertTrue(table.localToScene(table.getBoundsInLocal()).getMaxY() <= footer + 1);
                        table.scrollTo(59);
                        card.layout();
                        table.layout();
                        assertTrue(table.lookupAll(".table-row-cell").stream()
                                .anyMatch(node -> node instanceof TableRow<?> row && row.getIndex() == 59 && row.isVisible()));
                        assertEquals(footer, card.getBottom().getBoundsInParent().getMinY(), 1);
                    }
                }
            } finally {
                SessionManager.clearSession();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    @Test
    void historyFiltersCombineAndResetWithoutLosingSortOrder() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
            var loader = new FXMLLoader(getClass().getResource("/view/customer_detail.fxml"), bundle);
            loader.load();
            CustomerDetailController controller = loader.getController();
            var fields = loader.getNamespace();
            var search = (TextField) fields.get("historySearch");
            var start = (DatePicker) fields.get("historyStart");
            var end = (DatePicker) fields.get("historyEnd");
            var clear = (Button) fields.get("clearHistoryFilters");
            var tab = (Tab) fields.get("historyTab");
            @SuppressWarnings("unchecked")
            var table = (TableView<ServiceTicketDTO>) fields.get("historyTable");

            var day = LocalDate.of(2027, 1, 1);
            var older = new ServiceTicketDTO();
            older.setCreatedAt(day.minusDays(1).atTime(23, 30));
            older.setDescription("Klima arızası");
            older.setStatus("ASSIGNED");
            var newer = new ServiceTicketDTO();
            newer.setScheduledDate(day.atStartOfDay());
            newer.setAssignedTechnicianName("Ayşe Yıldız");
            newer.setDescription("Klima bakımı");
            newer.setStatus("COMPLETED");
            controller.setServiceHistory(List.of(newer, older));
            table.getSortOrder().add(table.getColumns().get(0));
            assertEquals(List.of(older, newer), table.getItems());
            assertTrue(clear.isDisabled());

            search.setText("klima");
            start.setValue(start.getConverter().fromString("1.1.2027"));
            end.setValue(day);
            assertEquals(List.of(newer), table.getItems());
            assertTrue(tab.getText().endsWith("1/2"));
            search.setText("yildiz tamamlandi");
            controller.setServiceHistory(List.of(older, newer));
            assertEquals(List.of(newer), table.getItems());
            search.setText("kombi");
            assertTrue(table.getItems().isEmpty());
            assertTrue(((Label) table.getPlaceholder()).getText().contains("bulunamadı"));
            end.setValue(day.minusDays(1));
            assertTrue(((Label) table.getPlaceholder()).getText().contains("sonra olamaz"));

            clear.fire();
            assertTrue(clear.isDisabled());
            assertEquals(List.of(older, newer), table.getItems());
            search.setText("klima");
            start.setValue(day);
            controller.setCustomer(null);
            assertTrue(clear.isDisabled());
            assertTrue(table.getItems().isEmpty());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    @Test
    void equipmentAndCalendarShortcutsLimitOnlyTheReportedRows() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
            SessionManager.setSession("fixture", "Test", "COMPANY_ADMIN", 1L, "PATRON",
                    Map.of("SERVICE_TICKETS", true, "SERVICE_PDF_EXPORT", true, "FINANCE_MODULE", true));
            try {
                var loader = new FXMLLoader(getClass().getResource("/view/customer_detail.fxml"), bundle);
                BorderPane root = loader.load();
                var scene = ThemeHelper.createDialogScene(root, 738, 500);
                var fields = loader.getNamespace();
                CustomerDetailController controller = loader.getController();
                var selector = (ComboBox<?>) fields.get("historyDevice");
                var tabs = (TabPane) fields.get("detailTabs");
                assertTrue(tabs.getTabs().containsAll(List.of(fields.get("balanceTab"), fields.get("maintenanceTab"))));
                var pdf = (Button) fields.get("historyPdf");
                assertTrue(pdf.isVisible());
                assertTrue(pdf.isDisabled());
                var today = LocalDate.now(java.time.ZoneId.of("Europe/Istanbul"));
                var first = new ServiceTicketDTO();
                first.setId(283L);
                first.setDescription("Klima bakım");
                first.setEquipmentId(7L);
                first.setScheduledDate(today.minusDays(6).atTime(23, 59));
                first.setStatus("COMPLETED");
                first.setTechnicianPrivateNote("Gizli teknisyen notu");
                var older = new ServiceTicketDTO();
                older.setEquipmentId(7L);
                older.setDescription("Klima filtre değişimi");
                older.setCreatedAt(today.minusDays(7).atStartOfDay());
                var other = new ServiceTicketDTO();
                other.setEquipmentId(8L);
                other.setCreatedAt(today.atStartOfDay());
                var unknown = new ServiceTicketDTO();
                unknown.setEquipmentId(99L);
                var missing = new ServiceTicketDTO();
                controller.setServiceHistory(List.of(first, older, other, unknown, missing));
                assertFalse(pdf.isDisabled());
                selector.getSelectionModel().select(1);
                assertEquals(2, controller.reportRows().size());
                var salon = new Unit(7L, 1, 1L, null, null, "Salon", null, null, null, "NONE");
                var sameName = new Unit(8L, 1, 1L, null, null, "Salon", null, null, null, "NONE");
                controller.setEquipment(List.of(sameName, salon));
                assertEquals("Salon · #7", selector.getValue().toString());
                assertEquals(2, controller.reportRows().size());
                assertTrue(selector.getItems().stream().anyMatch(x -> x.toString().equals("Cihaz #99")));
                var start = (DatePicker) fields.get("historyStart");
                var end = (DatePicker) fields.get("historyEnd");
                ((Button) fields.get("weekRange")).fire();
                assertEquals(today.minusDays(6), start.getValue());
                assertEquals(today, end.getValue());
                assertEquals(1, controller.reportRows().size());
                var row = controller.reportRows().getFirst();
                assertEquals(283L, row.id());
                assertEquals("Salon · #7", row.device());
                assertEquals("Tamamlandı", row.status());
                assertFalse(row.toString().contains("Gizli"));
                ((Button) fields.get("monthRange")).fire();
                assertEquals(today.minusDays(29), start.getValue());
                assertEquals(2, controller.reportRows().size());
                ((TextField) fields.get("historySearch")).setText("filtre");
                assertEquals(1, controller.reportRows().size());
                ((Button) fields.get("yearRange")).fire();
                assertEquals(today.withDayOfYear(1), start.getValue());
                assertEquals(today.withDayOfYear(today.lengthOfYear()), end.getValue());
                ((Button) fields.get("clearHistoryFilters")).fire();
                assertEquals(5, controller.reportRows().size());
                selector.getSelectionModel().selectLast();
                assertSame(CustomerDevice.MISSING, selector.getValue());
                assertEquals(1, controller.reportRows().size());
                root.applyCss();
                root.layout();
                var table = (TableView<?>) fields.get("historyTable");
                assertTrue(table.getHeight() >= 190);
                assertTrue(table.getVisibleLeafColumns().stream().mapToDouble(c -> c.getWidth()).sum()
                        <= table.getWidth() + 1);
                assertSame(root, scene.getRoot());
            } finally {
                SessionManager.clearSession();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    @Test
    void customerToolsRespectRoleAndPlan() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
            try {
                for (String role : List.of("COMPANY_ADMIN", "TECHNICIAN")) {
                    boolean tech = role.equals("TECHNICIAN");
                    SessionManager.setSession("fixture", "Test", role, 1L, "TEST",
                            Map.of("SERVICE_TICKETS", tech, "FINANCE_MODULE", tech, "SERVICE_PDF_EXPORT", tech));
                    var loader = new FXMLLoader(getClass().getResource("/view/customer_detail.fxml"), bundle);
                    loader.load();
                    var fields = loader.getNamespace();
                    var tabs = (TabPane) fields.get("detailTabs");
                    assertFalse(tabs.getTabs().contains(fields.get("balanceTab")));
                    assertFalse(tabs.getTabs().contains(fields.get("maintenanceTab")));
                    assertFalse(((Button) fields.get("historyPdf")).isVisible());
                    assertFalse(((Button) fields.get("newTicket")).isVisible());
                }
            } finally {
                SessionManager.clearSession();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    @Test
    void cardTicketPostsTheFixedCustomerAndDeviceOnlyOnce() throws Exception {
        var requests = new CopyOnWriteArrayList<String>();
        var posted = new CompletableFuture<String>();
        var saved = new CompletableFuture<Boolean>();
        var client = new okhttp3.OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            String path = request.url().encodedPath();
            requests.add(request.method() + " " + path);
            boolean post = request.method().equals("POST");
            if (post) {
                var buffer = new okio.Buffer();
                request.body().writeTo(buffer);
                posted.complete(buffer.readUtf8());
            }
            return new okhttp3.Response.Builder().request(request)
                    .protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("OK")
                    .body(okhttp3.ResponseBody.create(okhttp3.MediaType.parse("application/json"), post ? "{}" : "[]"))
                    .build();
        }).build();
        var offline = RetrofitClient.getClient().newBuilder().baseUrl("http://127.0.0.1:1/").client(client).build();
        var task = new FutureTask<Void>(() -> {
            var customer = new CustomerDTO();
            customer.setId(23L);
            customer.setName("Ada Konakları");
            var form = new TicketDialogController(customer, offline);
            var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
            var loader = new FXMLLoader(getClass().getResource("/view/ticket_dialog.fxml"), bundle);
            loader.setControllerFactory(type -> form);
            javafx.scene.Parent root = loader.load();
            var stage = new javafx.stage.Stage();
            stage.setScene(ThemeHelper.createDialogScene(root, 740, 580));
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            var fields = loader.getNamespace();
            assertFalse(((Node) fields.get("customerPicker")).isManaged());
            assertTrue(((Label) fields.get("customerIdentity")).getText().contains("Ada Konakları"));
            var unit = new CustomerDevice(42L, "Salon");
            form.setDevices(List.of(unit), unit);
            form.setOnSaveSuccess(() -> saved.complete(true));
            ((TextField) fields.get("descriptionField")).setText("Klima bakımı");
            var save = (Button) fields.get("saveTicketButton");
            assertSame(stage, save.getScene().getWindow());
            save.fire();
            assertTrue(save.isDisabled());
            save.fire();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
        assertTrue(saved.get(10, TimeUnit.SECONDS));
        var body = JsonParser.parseString(posted.get(5, TimeUnit.SECONDS)).getAsJsonObject();
        assertEquals(23L, body.get("customerId").getAsLong());
        assertEquals(42L, body.get("equipmentId").getAsLong());
        assertEquals("Klima bakımı", body.get("description").getAsString());
        assertEquals(1, requests.stream().filter("POST /api/tickets"::equals).count());
        assertFalse(requests.contains("GET /api/customers"));
    }
}
