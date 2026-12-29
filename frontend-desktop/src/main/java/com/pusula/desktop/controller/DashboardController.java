package com.pusula.desktop.controller;

import com.pusula.desktop.util.TableUiHelper;
import com.pusula.desktop.util.ThemeHelper;
import com.pusula.desktop.util.UTF8Control;
import com.pusula.desktop.util.NotificationService;

import com.pusula.desktop.api.CustomerApi;
import com.pusula.desktop.api.InventoryApi;
import com.pusula.desktop.api.ReportsApi;
import com.pusula.desktop.api.ServiceTicketApi;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.network.RetrofitClient;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.input.KeyCode;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import org.kordamp.ikonli.materialdesign2.MaterialDesignF;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;

import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class DashboardController {

    private static final Locale TR = Locale.forLanguageTag("tr-TR");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEE", TR);
    private static final PseudoClass MUTED = PseudoClass.getPseudoClass("muted");
    private static final int WIDE_LAYOUT_MIN_WIDTH = 752;

    @FXML
    private VBox alertContainer;

    @FXML
    private Label lastUpdatedLabel;

    @FXML
    private Label dateLabel;

    @FXML
    private Label activeTicketsLabel;

    @FXML
    private Label unassignedTicketsLabel;

    @FXML
    private Label criticalStockLabel;

    @FXML
    private Label pendingProposalsLabel;

    @FXML
    private HBox activeTicketsCard;

    @FXML
    private HBox unassignedTicketsCard;

    @FXML
    private HBox criticalStockCard;

    @FXML
    private HBox pendingProposalsCard;

    @FXML
    private Label activeTicketsIcon;

    @FXML
    private Label unassignedTicketsIcon;

    @FXML
    private Label criticalStockIcon;

    @FXML
    private Label pendingProposalsIcon;

    @FXML
    private LineChart<String, Number> performanceChart;
    @FXML
    private CategoryAxis xAxis;
    @FXML
    private NumberAxis performanceYAxis;
    @FXML
    private Label performanceSummaryLabel;
    @FXML
    private VBox performanceEmptyBox;
    @FXML private SplitPane workspace;
    @FXML private VBox performancePanel;
    @FXML private FlowPane summaryGrid;
    @FXML private ScrollPane legendScroll;
    @FXML private FlowPane performanceLegend;
    @FXML private Label performanceEmptyIcon;
    @FXML private Label agendaEmptyIcon;

    private MainDashboardController mainController;

    public void setMainController(MainDashboardController mainController) {
        this.mainController = mainController;
    }

    @FXML
    private ListView<ServiceTicketDTO> agendaListView;

    @FXML
    private Label agendaCountLabel;

    @FXML
    private VBox agendaEmptyBox;

    private ResourceBundle resourceBundle;
    private final ObservableList<ServiceTicketDTO> agendaItems = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        dateLabel.setText(LocalDate.now().format(DAY));
        dateLabel.setGraphic(FontIcon.of(MaterialDesignC.CALENDAR_MONTH_OUTLINE, 19));
        lastUpdatedLabel.setGraphic(FontIcon.of(MaterialDesignC.CLOCK_OUTLINE, 15));

        resourceBundle = ResourceBundle.getBundle("i18n.messages", TR, new UTF8Control());
        // Let the key wrap before showing its own scrollbar on large teams.
        legendScroll.minHeightProperty().bind(Bindings.min(legendScroll.maxHeightProperty(),
                Bindings.max(34, performanceLegend.heightProperty().add(16))));

        summaryGrid.widthProperty().addListener((observable, oldWidth, newWidth) -> {
            double width = newWidth.doubleValue();
            int columns = width >= WIDE_LAYOUT_MIN_WIDTH ? 4 : width >= 388 ? 2 : 1;
            double tileWidth = Math.floor((width - (columns - 1) * summaryGrid.getHgap()) / columns);
            for (var tile : summaryGrid.getChildren()) ((Region) tile).setPrefWidth(tileWidth);
            sizeWorkspace();
        });
        setupDashboardIcons();
        setupAgendaList();
        loadDashboardData();
        loadPerformanceChart();
        sizeWorkspace();

        configureCardAccess(activeTicketsCard, activeTicketsLabel, "Aktif servis işleri", this::handleActiveTicketsClick);
        configureCardAccess(unassignedTicketsCard, unassignedTicketsLabel, "Atama bekleyen servis işleri",
                this::handleUnassignedTicketsClick);
        configureCardAccess(criticalStockCard, criticalStockLabel, "Kritik stok", this::handleCriticalStockClick);
        configureCardAccess(pendingProposalsCard, pendingProposalsLabel, "Taslak teklifler", this::handlePendingProposalsClick);
    }

    private void configureCardAccess(HBox card, Label value, String title, Runnable action) {
        card.setFocusTraversable(true);
        card.setAccessibleRole(AccessibleRole.BUTTON);
        card.accessibleTextProperty().bind(Bindings.concat(title, " · ", value.textProperty()));
        card.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                action.run();
                event.consume();
            }
        });
    }

    private void setupDashboardIcons() {
        setDashboardIcon(activeTicketsIcon, MaterialDesignC.CLIPBOARD_TEXT_OUTLINE);
        setDashboardIcon(unassignedTicketsIcon, MaterialDesignA.ACCOUNT_CLOCK_OUTLINE);
        setDashboardIcon(criticalStockIcon, MaterialDesignC.CUBE_OUTLINE);
        setDashboardIcon(pendingProposalsIcon, MaterialDesignF.FILE_DOCUMENT_EDIT_OUTLINE);
        setDashboardIcon(performanceEmptyIcon, MaterialDesignC.CHART_TIMELINE_VARIANT);
        setDashboardIcon(agendaEmptyIcon, MaterialDesignC.CALENDAR_CHECK_OUTLINE);
    }

    private void setDashboardIcon(Label target, org.kordamp.ikonli.Ikon icon) {
        if (target == null) return;
        target.setText("");
        target.setGraphic(FontIcon.of(icon, 22));
    }

    @FXML
    private void handleActiveTicketsClick() {
        if (mainController != null) {
            mainController.openServiceList(ServiceTicketController.TicketFilter.ACTIVE);
        }
    }

    @FXML
    private void handleUnassignedTicketsClick() {
        if (mainController != null) mainController.showServiceManagement();
    }

    @FXML
    private void handleCriticalStockClick() {
        if (mainController != null) {
            mainController.showInventory(true);
        }
    }

    @FXML
    private void handlePendingProposalsClick() {
        if (mainController != null) {
            mainController.openProposals(true);
        }
    }

    private void setupAgendaList() {
        agendaListView.setItems(agendaItems);
        agendaListView.setCellFactory(lv -> new AgendaCardCell());
        // Fit whole appointments in the visible space while keeping short agendas compact.
        agendaListView.fixedCellSizeProperty().bind(Bindings.createDoubleBinding(() -> {
            double height = agendaListView.getHeight();
            int rows = Math.max(1, Math.min(agendaItems.size(), (int) (height / 64)));
            return Math.clamp(Math.floor(height / rows), 64, rows >= 5 ? 128 : 88);
        }, agendaListView.heightProperty(), agendaItems));
    }

    private void updateAgendaEmptyState() {
        boolean empty = agendaItems.isEmpty();
        agendaEmptyBox.setVisible(empty);
        agendaEmptyBox.setManaged(empty);
        agendaListView.setVisible(!empty);
        agendaListView.setManaged(!empty);
        sizeWorkspace();
        agendaCountLabel.setText(Integer.toString(agendaItems.size()));
        agendaCountLabel.setAccessibleText(agendaItems.size() + " randevu");
    }

    private void sizeWorkspace() {
        boolean hasChart = workspace.getItems().contains(performancePanel);
        boolean stacked = hasChart && summaryGrid.getWidth() > 0 && summaryGrid.getWidth() < WIDE_LAYOUT_MIN_WIDTH;
        Orientation orientation = stacked ? Orientation.VERTICAL : Orientation.HORIZONTAL;
        if (workspace.getOrientation() != orientation) {
            workspace.setOrientation(orientation);
            workspace.setDividerPositions(stacked ? 0.5 : 0.56);
        }
        boolean empty = (!hasChart || performanceEmptyBox.isVisible()) && agendaEmptyBox.isVisible();
        workspace.setMinHeight(stacked ? (empty ? 460 : 640) : (empty ? 220 : 300));
        workspace.setPrefHeight(stacked ? (empty ? 490 : 720) : (empty ? 260 : 440));
        // Let the chart and a full schedule use the remaining height on larger displays.
        boolean compactAgenda = !hasChart && agendaItems.size() < 5;
        workspace.setMaxHeight(stacked ? 840 : empty ? 300 : compactAgenda ? 440 : Double.MAX_VALUE);
    }

    private void setAgendaItems(List<ServiceTicketDTO> tickets) {
        agendaItems.setAll(tickets.stream()
                .sorted(Comparator.comparing(ServiceTicketDTO::getScheduledDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList());
        updateAgendaEmptyState();
    }

    private class AgendaCardCell extends ListCell<ServiceTicketDTO> {
        private final HBox card = new HBox(10);
        private final Label timeLabel = new Label();
        private final Label customerLabel = new Label();
        private final Label statusBadge = new Label();
        private final Label techLabel = new Label();

        AgendaCardCell() {
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setPrefWidth(0);
            card.prefWidthProperty().bind(widthProperty().subtract(2));
            card.prefHeightProperty().bind(agendaListView.fixedCellSizeProperty());
            card.getStyleClass().add("agenda-entry");
            card.setAlignment(Pos.CENTER_LEFT);
            timeLabel.getStyleClass().add("agenda-time");
            customerLabel.getStyleClass().add("agenda-customer");
            techLabel.getStyleClass().add("agenda-technician");
            VBox slot = new VBox(5, timeLabel, statusBadge);
            slot.getStyleClass().add("agenda-slot");

            Region before = new Region();
            Region marker = new Region();
            Region after = new Region();
            before.getStyleClass().add("agenda-rail");
            after.getStyleClass().add("agenda-rail");
            marker.getStyleClass().add("agenda-marker");
            VBox.setVgrow(before, Priority.ALWAYS);
            VBox.setVgrow(after, Priority.ALWAYS);
            before.visibleProperty().bind(indexProperty().greaterThan(0));
            after.visibleProperty().bind(indexProperty().lessThan(Bindings.size(agendaItems).subtract(1)));
            VBox timeline = new VBox(before, marker, after);
            timeline.setAlignment(Pos.CENTER);

            VBox content = new VBox(4, customerLabel, techLabel);
            content.setMinWidth(0);
            content.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(content, Priority.ALWAYS);
            Button callBtn = new Button();
            Button openBtn = new Button();
            callBtn.getStyleClass().addAll("icon-button", "agenda-contact");
            openBtn.getStyleClass().add("icon-button");
            callBtn.setGraphic(FontIcon.of(MaterialDesignP.PHONE_OUTLINE, 17));
            callBtn.setTooltip(new Tooltip("Müşteri iletişim bilgisini göster"));
            callBtn.setAccessibleText("Müşteri iletişim bilgisini göster");
            openBtn.setGraphic(FontIcon.of(MaterialDesignC.CHEVRON_RIGHT, 20));
            openBtn.setTooltip(new Tooltip("Servis fişini aç"));
            openBtn.setAccessibleText("Servis fişini aç");
            HBox actions = new HBox(2, callBtn, openBtn);
            actions.setAlignment(Pos.CENTER_RIGHT);
            actions.setOnMouseClicked(event -> event.consume());
            card.getChildren().addAll(slot, timeline, content, actions);

            card.setOnMouseClicked(e -> {
                if (isEmpty() || getItem() == null) {
                    return;
                }
                openTicketDetails(getItem());
            });

            callBtn.setOnAction(e -> {
                if (getItem() != null) handleCallCustomer(getItem());
                e.consume();
            });
            openBtn.setOnAction(e -> {
                if (getItem() != null) openTicketDetails(getItem());
                e.consume();
            });

        }

        @Override
        protected void updateItem(ServiceTicketDTO ticket, boolean empty) {
            super.updateItem(ticket, empty);
            if (empty || ticket == null) {
                setGraphic(null);
                return;
            }

            LocalDateTime scheduled = ticket.getScheduledDate();
            timeLabel.setText(scheduled != null ? scheduled.format(TIME) : "—");

            String customer = ticket.getCustomerName();
            customerLabel.setText(customer != null && !customer.isBlank()
                    ? TableUiHelper.toTitleCase(customer)
                    : "Müşteri #" + ticket.getCustomerId());

            TableUiHelper.applyStatusBadge(statusBadge, ticket.getStatus(), resourceBundle);

            if (ticket.getAssignedTechnicianId() == null) {
                techLabel.setText(resourceBundle.getString("dashboard.unassigned"));
            } else {
                String tech = ticket.getAssignedTechnicianName();
                techLabel.setText(tech != null && !tech.isBlank() ? tech : "Teknisyen #" + ticket.getAssignedTechnicianId());
            }

            String description = String.join(" · ", timeLabel.getText(), customerLabel.getText(),
                    techLabel.getText(), statusBadge.getText());
            card.setAccessibleText(description);
            customerLabel.setTooltip(new Tooltip(customerLabel.getText()));
            techLabel.setTooltip(new Tooltip(techLabel.getText()));
            setGraphic(card);
        }
    }

    private void handleCallCustomer(ServiceTicketDTO ticket) {
        if (ticket.getCustomerId() != null) {
            CustomerApi customerApi = RetrofitClient.getClient().create(CustomerApi.class);
            customerApi.getCustomerById(ticket.getCustomerId()).enqueue(new retrofit2.Callback<>() {
                @Override
                public void onResponse(retrofit2.Call<CustomerDTO> call, retrofit2.Response<CustomerDTO> response) {
                    if (response.isSuccessful() && response.body() != null) {
                        Platform.runLater(() -> {
                            NotificationService.modal(ownerWindow(), NotificationService.Kind.INFO,
                                    "Müşteri İletişim", response.body().getName() + " · " + response.body().getPhone());
                        });
                    }
                }

                @Override
                public void onFailure(retrofit2.Call<CustomerDTO> call, Throwable t) {
                    Platform.runLater(() -> {
                        NotificationService.modal(ownerWindow(), NotificationService.Kind.ERROR,
                                "Müşteri Bilgisi Alınamadı", "Bağlantıyı kontrol edip yeniden deneyin.");
                    });
                }
            });
        }
    }

    private void openTicketDetails(ServiceTicketDTO ticket) {
        try {
            java.util.ResourceBundle bundle = java.util.ResourceBundle.getBundle("i18n.messages",
                    new java.util.Locale("tr", "TR"), new UTF8Control());
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/ticket_details.fxml"), bundle);
            javafx.scene.Parent root = loader.load();

            TicketDetailsController controller = loader.getController();
            controller.setTicket(ticket);

            javafx.stage.Stage stage = new javafx.stage.Stage();
            com.pusula.desktop.util.StageHelper.setIcon(stage);
            stage.setTitle(bundle.getString("ticket.details.window_title") + " - " + ticket.getId());
            stage.setScene(ThemeHelper.createDialogScene(root));
            ThemeHelper.configureDialogStage(stage, ownerWindow(), ThemeHelper.DialogProfile.DETAIL);
            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            stage.showAndWait();

            // Refresh data after closing details
            loadDashboardData();
        } catch (Exception e) {
            e.printStackTrace();
            NotificationService.modal(ownerWindow(), NotificationService.Kind.ERROR,
                    "Detaylar Açılamadı", e.getMessage());
        }
    }

    private javafx.stage.Window ownerWindow() {
        return agendaListView != null && agendaListView.getScene() != null
                ? agendaListView.getScene().getWindow()
                : null;
    }

    private void loadPerformanceChart() {
        if (!com.pusula.desktop.util.SessionManager.isAdmin()) {
            workspace.getItems().remove(performancePanel);
            return;
        }
        ReportsApi reportsApi = RetrofitClient.getClient().create(ReportsApi.class);
        reportsApi.getTechnicianPerformance().enqueue(new retrofit2.Callback<>() {
            @Override
            public void onResponse(retrofit2.Call<Map<String, Map<String, Integer>>> call,
                    retrofit2.Response<Map<String, Map<String, Integer>>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> populateChart(response.body()));
                } else {
                    Platform.runLater(DashboardController.this::showPerformanceProblem);
                }
            }

            @Override
            public void onFailure(retrofit2.Call<Map<String, Map<String, Integer>>> call, Throwable t) {
                System.err.println("Failed to load performance data: " + t.getMessage());
                Platform.runLater(DashboardController.this::showPerformanceProblem);
            }
        });
    }

    private void showPerformanceProblem() {
        workspace.getItems().remove(performancePanel);
        sizeWorkspace();
        showDashboardProblem("Teknisyen performansı şu anda alınamıyor. Diğer özetler kullanılabilir.");
    }

    private void populateChart(Map<String, Map<String, Integer>> data) {
        performanceChart.getData().clear();
        performanceLegend.getChildren().clear();

        LocalDate today = LocalDate.now();
        List<LocalDate> days = today.minusDays(6).datesUntil(today.plusDays(1)).toList();
        xAxis.setAutoRanging(false);
        xAxis.setCategories(FXCollections.observableArrayList(days.stream().map(WEEKDAY::format).toList()));

        int maximum = 0;
        int completedTotal = 0;

        // Stable ordering keeps the legend and series colours consistent between refreshes.
        var technicians = new ArrayList<>(data.entrySet());
        technicians.sort(Map.Entry.comparingByKey(Collator.getInstance(TR)));
        for (var entry : technicians) {
            String techName = entry.getKey();
            Map<String, Integer> dailyCounts = entry.getValue();

            XYChart.Series<String, Number> series = new XYChart.Series<>();
            series.setName(techName);
            int total = 0;
            for (LocalDate day : days) {
                int count = dailyCounts.getOrDefault(day.toString(), 0);
                maximum = Math.max(maximum, count);
                total += count;
                series.getData().add(new XYChart.Data<>(day.format(WEEKDAY), count));
            }
            if (total == 0) continue;
            completedTotal += total;
            performanceChart.getData().add(series);
            for (int i = 0; i < days.size(); i++) {
                var point = series.getData().get(i);
                String text = days.get(i).format(DAY) + "\n" + techName + " · " + point.getYValue() + " iş";
                Tooltip.install(point.getNode(), new Tooltip(text));
            }
            addTechnicianKey(series, total);
        }

        double tickUnit = maximum <= 6 ? 1 : maximum <= 12 ? 2 : Math.ceil(maximum / 30.0) * 5;
        double upperBound = Math.max(3, Math.ceil((maximum + 0.5) / tickUnit)) * tickUnit;
        performanceYAxis.setAutoRanging(false);
        performanceYAxis.setLowerBound(0);
        performanceYAxis.setUpperBound(upperBound);
        performanceYAxis.setTickUnit(tickUnit);

        boolean hasData = completedTotal > 0;
        performanceChart.setVisible(hasData);
        performanceChart.setManaged(hasData);
        legendScroll.setVisible(hasData);
        legendScroll.setManaged(hasData);
        performanceEmptyBox.setVisible(!hasData);
        performanceEmptyBox.setManaged(!hasData);
        sizeWorkspace();
        performanceSummaryLabel.setText(hasData
                ? performanceChart.getData().size() + " teknisyen · " + completedTotal + " iş tamamlandı"
                : "Tamamlanan servis işleri");
    }

    private void addTechnicianKey(XYChart.Series<String, Number> series, int total) {
        Region dot = new Region();
        dot.getStyleClass().add("performance-dot");
        series.getNode().getStyleClass().stream().filter(name -> name.startsWith("default-color"))
                .forEach(dot.getStyleClass()::add);
        Label name = new Label(series.getName());
        name.setMaxWidth(200);
        name.setTooltip(new Tooltip(series.getName()));
        Label count = new Label(Integer.toString(total));
        count.getStyleClass().add("performance-total");
        HBox key = new HBox(7, dot, name, count);
        key.getStyleClass().add("performance-technician");
        key.setAlignment(Pos.CENTER_LEFT);
        key.setAccessibleText(series.getName() + " · " + total + " tamamlanan iş");
        key.setFocusTraversable(true);
        key.hoverProperty().addListener((observable, oldValue, newValue) -> highlightTechnician());
        key.focusedProperty().addListener((observable, oldValue, newValue) -> highlightTechnician());
        performanceLegend.getChildren().add(key);
    }

    // Highlight one technician even when several series coincide or reuse a colour.
    private void highlightTechnician() {
        var keys = performanceLegend.getChildren();
        int active = -1;
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i).isFocused()) active = i;
            if (keys.get(i).isHover()) {
                active = i;
                break;
            }
        }
        for (int i = 0; i < performanceChart.getData().size(); i++) {
            boolean muted = active >= 0 && active != i;
            var series = performanceChart.getData().get(i);
            series.getNode().pseudoClassStateChanged(MUTED, muted);
            for (var point : series.getData()) point.getNode().pseudoClassStateChanged(MUTED, muted);
        }
    }

    private void loadDashboardData() {
        // 1. Active Tickets
        ServiceTicketApi ticketApi = RetrofitClient.getClient().create(ServiceTicketApi.class);
        ticketApi.getAllTicketsForDashboard().enqueue(new retrofit2.Callback<>() {
            @Override
            public void onResponse(retrofit2.Call<java.util.List<ServiceTicketDTO>> call,
                    retrofit2.Response<java.util.List<ServiceTicketDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    long activeCount = response.body().stream()
                            .filter(ServiceTicketController::isActive)
                            .count();
                    long unassignedCount = response.body().stream()
                            .filter(ServiceTicketController::isPendingUnassigned)
                            .count();
                            
                    // SLA Checker
                    long delayedCount = response.body().stream()
                            .filter(ServiceTicketController::isOverdue)
                            .count();

                    Platform.runLater(() -> {
                        activeTicketsLabel.setText(Long.toString(activeCount));
                        unassignedTicketsLabel.setText(Long.toString(unassignedCount));
                        updateLastRefreshed();
                        
                        if (alertContainer != null) {
                            alertContainer.getChildren().removeIf(node ->
                                    node.getStyleClass().contains("dashboard-alert-critical"));
                            if (delayedCount > 0) {
                                Hyperlink alertText = new Hyperlink(delayedCount
                                        + " servis işi 48 saatten uzun süredir açık. Geciken işleri görüntüleyin.");
                                alertText.setGraphic(FontIcon.of(MaterialDesignA.ALERT_CIRCLE_OUTLINE, 18));
                                alertText.setMaxWidth(Double.MAX_VALUE);
                                alertText.setWrapText(true);
                                alertText.setOnAction(event -> {
                                    if (mainController != null) mainController.openServiceList(ServiceTicketController.TicketFilter.OVERDUE);
                                });
                                alertText.getStyleClass().add("dashboard-alert-critical");
                                alertContainer.getChildren().add(alertText);
                            }
                            boolean hasAlerts = !alertContainer.getChildren().isEmpty();
                            alertContainer.setVisible(hasAlerts);
                            alertContainer.setManaged(hasAlerts);
                        }
                    });

                    // Agenda (Today's tickets)
                    java.util.List<ServiceTicketDTO> todayTickets = response.body().stream()
                            .filter(t -> t.getScheduledDate() != null &&
                                    t.getScheduledDate().toLocalDate().isEqual(java.time.LocalDate.now()))
                            .collect(java.util.stream.Collectors.toList());

                    Platform.runLater(() -> setAgendaItems(todayTickets));
                } else if (response.code() == 403) {
                    Platform.runLater(() -> {
                        activeTicketsLabel.setText("0");
                        unassignedTicketsLabel.setText("0");
                        setAgendaItems(java.util.List.of());
                    });
                } else {
                    Platform.runLater(() -> showDashboardProblem(
                            "Servis özeti alınamadı (HTTP " + response.code() + ")."));
                }
            }

            @Override
            public void onFailure(retrofit2.Call<java.util.List<ServiceTicketDTO>> call, Throwable t) {
                System.err.println("Failed to fetch tickets: " + t.getMessage());
                Platform.runLater(() -> showDashboardProblem(
                        "Servis verilerine ulaşılamadı. Bağlantıyı kontrol edip yeniden deneyin."));
            }
        });

        // 2. Critical Stock
        InventoryApi inventoryApi = RetrofitClient.getClient().create(InventoryApi.class);
        inventoryApi.getAllInventory().enqueue(new retrofit2.Callback<>() {
            @Override
            public void onResponse(retrofit2.Call<java.util.List<com.pusula.desktop.dto.InventoryDTO>> call,
                    retrofit2.Response<java.util.List<com.pusula.desktop.dto.InventoryDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    long criticalCount = response.body().stream()
                            .filter(i -> i.getQuantity().compareTo(i.getCriticalLevel()) <= 0)
                            .count();
                    Platform.runLater(() -> criticalStockLabel.setText(Long.toString(criticalCount)));
                }
            }

            @Override
            public void onFailure(retrofit2.Call<java.util.List<com.pusula.desktop.dto.InventoryDTO>> call,
                    Throwable t) {
                System.err.println("Failed to fetch inventory: " + t.getMessage());
                Platform.runLater(() -> criticalStockLabel.setText("—"));
            }
        });

        // 3. Pending Proposals
        com.pusula.desktop.api.ProposalApi proposalApi = RetrofitClient.getClient()
                .create(com.pusula.desktop.api.ProposalApi.class);
        proposalApi.getAllProposals().enqueue(new retrofit2.Callback<>() {
            @Override
            public void onResponse(retrofit2.Call<java.util.List<com.pusula.desktop.dto.ProposalDTO>> call,
                    retrofit2.Response<java.util.List<com.pusula.desktop.dto.ProposalDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    // Count DRAFT proposals (pending to be sent)
                    long draftCount = response.body().stream()
                            .filter(p -> "DRAFT".equalsIgnoreCase(p.getStatus()))
                            .count();
                    Platform.runLater(() -> pendingProposalsLabel.setText(Long.toString(draftCount)));
                } else {
                    Platform.runLater(() -> pendingProposalsLabel.setText("—"));
                }
            }

            @Override
            public void onFailure(retrofit2.Call<java.util.List<com.pusula.desktop.dto.ProposalDTO>> call,
                    Throwable t) {
                System.err.println("Failed to fetch proposals: " + t.getMessage());
                Platform.runLater(() -> pendingProposalsLabel.setText("—"));
            }
        });
    }

    private void updateLastRefreshed() {
        if (lastUpdatedLabel != null) {
            lastUpdatedLabel.setText("Son güncelleme " + LocalDateTime.now().format(TIME));
        }
    }

    private void showDashboardProblem(String message) {
        if (alertContainer == null) return;
        boolean alreadyShown = alertContainer.getChildren().stream()
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .anyMatch(label -> message.equals(label.getText()));
        if (!alreadyShown) {
            Label alertText = new Label(message);
            alertText.setMaxWidth(Double.MAX_VALUE);
            alertText.setGraphic(FontIcon.of(MaterialDesignA.ALERT_CIRCLE_OUTLINE, 18));
            alertText.setWrapText(true);
            alertText.getStyleClass().add("dashboard-alert-warning");
            alertContainer.getChildren().add(alertText);
        }
        alertContainer.setVisible(true);
        alertContainer.setManaged(true);
    }
}
