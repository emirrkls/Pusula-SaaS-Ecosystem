package com.pusula.desktop.controller;

import com.pusula.desktop.util.UTF8Control;

import com.pusula.desktop.api.CustomerApi;
import com.pusula.desktop.api.ServiceTicketApi;
import com.pusula.desktop.api.UserApi;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.dto.BulkTicketAssignmentRequest;
import com.pusula.desktop.dto.SearchSuggestion;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.dto.UserDTO;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.AlertHelper;
import com.pusula.desktop.util.NotificationHelper;
import com.pusula.desktop.util.TableUiHelper;
import com.pusula.desktop.util.ThemeHelper;
import com.pusula.desktop.util.SessionManager;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.controlsfx.control.textfield.TextFields;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class ServiceTicketController {

    enum TicketFilter {
        PENDING_ASSIGNMENT,
        ACTIVE,
        OVERDUE,
        OPENED_TODAY,
        ASSIGNED,
        IN_PROGRESS,
        CLOSED,
        ALL
    }

    enum TicketSort {
        SCHEDULE_NEWEST("Randevu: Yeni → Eski"),
        SCHEDULE_OLDEST("Randevu: Eski → Yeni"),
        UPDATED_NEWEST("Son Güncellenen"),
        TICKET_NUMBER_DESC("Fiş No: Büyük → Küçük");

        private final String label;

        TicketSort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Europe/Istanbul");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.of("tr", "TR"));
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @FXML
    private TextField txtSearch;
    @FXML
    private DatePicker startDatePicker;
    @FXML
    private DatePicker endDatePicker;
    @FXML
    private ComboBox<TicketSort> sortComboBox;
    @FXML
    private FlowPane filterChipContainer;
    @FXML
    private HBox ticketColumns;
    @FXML
    private ListView<ServiceTicketDTO> ticketsListView;
    @FXML
    private Label resultCountLabel;
    @FXML
    private VBox emptyStateBox;
    @FXML private Label emptyTitle;
    @FXML private Label emptyHint;
    @FXML
    private StackPane loadingOverlay;
    @FXML
    private Button btnBulkAssign;

    private final ObservableList<ServiceTicketDTO> allTicketsList = FXCollections.observableArrayList();
    private FilteredList<ServiceTicketDTO> filteredList;
    private SortedList<ServiceTicketDTO> sortedList;
    private ResourceBundle resourceBundle;

    private SearchSuggestion selectedSuggestion = null;
    private org.controlsfx.control.textfield.AutoCompletionBinding<SearchSuggestion> autoCompletionBinding;
    private TicketFilter currentFilter = TicketFilter.PENDING_ASSIGNMENT;
    private final ToggleGroup filterToggleGroup = new ToggleGroup();
    private Long pendingOpenTicketId;

    public void openTicketWhenReady(Long ticketId) {
        pendingOpenTicketId = ticketId;
        openPendingTicketIfAvailable();
    }

    private void openPendingTicketIfAvailable() {
        if (pendingOpenTicketId == null) return;
        allTicketsList.stream().filter(ticket -> pendingOpenTicketId.equals(ticket.getId())).findFirst().ifPresent(ticket -> {
            pendingOpenTicketId = null;
            ticketsListView.getSelectionModel().select(ticket);
            openTicketDetails(ticket);
        });
    }

    @FXML
    public void initialize() {
        resourceBundle = ResourceBundle.getBundle("i18n.messages",
                java.util.Locale.of("tr", "TR"), new UTF8Control());

        setupTicketList();
        setupFilterChips();
        setupDateAndSortFilters();
        setupSmartSearch();
        btnBulkAssign.setVisible(false);
        btnBulkAssign.setManaged(false);
        loadTickets();
    }

    private void setupFilterChips() {
        filterChipContainer.getChildren().clear();
        for (TicketFilter filter : TicketFilter.values()) {
            ToggleButton chip = new ToggleButton(filterLabel(filter));
            chip.getStyleClass().add("filter-chip");
            chip.setUserData(filter);
            chip.setToggleGroup(filterToggleGroup);
            // Keep the applied filter visible even when its chip is clicked again.
            chip.setOnAction(event -> chip.setSelected(true));
            chip.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
                if (isSelected) {
                    currentFilter = filter;
                    applySortOrder();
                    updateFilters();
                }
            });
            filterChipContainer.getChildren().add(chip);
        }

        if (filterChipContainer.getChildren().getFirst() instanceof ToggleButton firstChip) {
            firstChip.setSelected(true);
        }
    }

    void selectFilter(TicketFilter filter) {
        filterToggleGroup.getToggles().stream()
                .filter(chip -> chip.getUserData() == filter)
                .findFirst().ifPresent(filterToggleGroup::selectToggle);
    }

    private void setupTicketList() {
        filteredList = new FilteredList<>(allTicketsList, this::matchesCurrentFilter);
        sortedList = new SortedList<>(filteredList);
        applySortOrder();

        ticketColumns.visibleProperty().bind(ticketsListView.widthProperty().greaterThanOrEqualTo(760));
        ticketColumns.managedProperty().bind(ticketColumns.visibleProperty());
        ticketColumns.prefWidthProperty().bind(ticketsListView.widthProperty().multiply(0.39));
        ticketsListView.setItems(sortedList);
        ticketsListView.setCellFactory(listView -> new TicketCardCell());
        ticketsListView.setOnKeyPressed(event -> {
            var selected = ticketsListView.getSelectionModel().getSelectedItem();
            if (event.getCode() == javafx.scene.input.KeyCode.ENTER && selected != null) {
                openTicketDetails(selected);
                event.consume();
            }
        });

        sortedList.addListener((javafx.collections.ListChangeListener<ServiceTicketDTO>) change -> updateEmptyState());
        updateEmptyState();
    }

    private void updateEmptyState() {
        boolean empty = sortedList.isEmpty();
        emptyStateBox.setVisible(empty);
        emptyStateBox.setManaged(empty);
        ticketsListView.setVisible(!empty);
        boolean validRange = hasValidDateRange();
        emptyTitle.setText(validRange ? "Bu filtrede sonuç yok" : "Tarih aralığını kontrol edin");
        emptyHint.setText(validRange ? "Başka bir durum seçebilir veya yeni servis işi açabilirsiniz."
                : "Başlangıç tarihi bitiş tarihinden sonra olamaz.");
        resultCountLabel.setText(sortedList.size() + " sonuç");
        updateBulkAssignButton();
    }

    private void setupDateAndSortFilters() {
        sortComboBox.setItems(FXCollections.observableArrayList(TicketSort.values()));
        sortComboBox.getSelectionModel().select(TicketSort.SCHEDULE_NEWEST);
        sortComboBox.valueProperty().addListener((obs, oldValue, newValue) -> applySortOrder());
        startDatePicker.valueProperty().addListener((obs, oldValue, newValue) -> updateFilters());
        endDatePicker.valueProperty().addListener((obs, oldValue, newValue) -> updateFilters());
    }

    private class TicketCardCell extends ListCell<ServiceTicketDTO> {
        private final Label customerLabel = new Label();
        private final Label numberLabel = new Label();
        private final Label descriptionLabel = new Label();
        private final Label dateLabel = new Label();
        private final Label timeLabel = new Label();
        private final Label technicianLabel = new Label();
        private final FontIcon technicianIcon = FontIcon.of(MaterialDesignA.ACCOUNT_OUTLINE, 17);
        private final Label compactDetails = new Label();
        private final Label statusBadge = new Label();
        private final HBox card = new HBox();

        TicketCardCell() {
            // Long descriptions should elide inside the row, never widen the virtual list.
            setPrefWidth(0);
            card.prefWidthProperty().bind(widthProperty());
            card.getStyleClass().add("ticket-card");
            card.setAlignment(Pos.CENTER_LEFT);

            customerLabel.getStyleClass().add("ticket-card-customer");
            numberLabel.getStyleClass().add("ticket-number");
            numberLabel.setMinWidth(Region.USE_PREF_SIZE);
            HBox heading = new HBox(9, customerLabel, numberLabel);
            heading.setAlignment(Pos.CENTER_LEFT);
            descriptionLabel.getStyleClass().add("ticket-card-description");
            compactDetails.getStyleClass().add("ticket-card-meta");
            compactDetails.visibleProperty().bind(ticketColumns.visibleProperty().not());
            compactDetails.managedProperty().bind(compactDetails.visibleProperty());
            VBox identity = new VBox(3, heading, descriptionLabel, compactDetails);
            identity.setMinWidth(0);
            identity.setPrefWidth(0);
            HBox.setHgrow(identity, Priority.ALWAYS);

            dateLabel.getStyleClass().add("ticket-date");
            timeLabel.getStyleClass().add("ticket-card-meta");
            VBox appointment = new VBox(3, dateLabel, timeLabel);
            appointment.getStyleClass().add("ticket-date-column");
            technicianLabel.getStyleClass().add("ticket-tech-column");
            technicianLabel.setGraphic(technicianIcon);
            technicianLabel.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(appointment, Priority.ALWAYS);
            HBox.setHgrow(technicianLabel, Priority.ALWAYS);
            HBox details = new HBox(appointment, technicianLabel);
            details.setAlignment(Pos.CENTER_LEFT);
            details.getStyleClass().add("ticket-columns");
            details.prefWidthProperty().bind(ticketColumns.prefWidthProperty());
            details.visibleProperty().bind(ticketColumns.visibleProperty());
            details.managedProperty().bind(details.visibleProperty());

            Region dot = new Region();
            dot.getStyleClass().add("status-dot");
            statusBadge.setGraphic(dot);
            StackPane status = new StackPane(statusBadge);
            status.getStyleClass().add("ticket-status-column");
            status.setAlignment(Pos.CENTER_LEFT);
            FontIcon chevron = FontIcon.of(MaterialDesignC.CHEVRON_RIGHT, 18);
            card.getChildren().addAll(identity, details, status, chevron);
            card.setOnMouseClicked(event -> {
                if (event.getButton() != javafx.scene.input.MouseButton.PRIMARY || getItem() == null) return;
                ticketsListView.getSelectionModel().select(getItem());
                openTicketDetails(getItem());
                event.consume();
            });
        }

        @Override
        protected void updateItem(ServiceTicketDTO ticket, boolean empty) {
            super.updateItem(ticket, empty);
            setText(null);
            if (empty || ticket == null) {
                setAccessibleText(null);
                setGraphic(null);
                return;
            }

            String name = value(ticket.getCustomerName());
            customerLabel.setText(name.isBlank() ? "Müşteri" : name);
            numberLabel.setText(ticket.getId() != null ? "#" + ticket.getId() : "");
            String description = value(ticket.getDescription()).replaceAll("\\R+", " ").strip();
            descriptionLabel.setText(description.isEmpty() ? "—" : description);

            String technician = value(ticket.getAssignedTechnicianName());
            technicianLabel.setText(technician.isBlank() ? "Atanmadı" : technician);
            technicianIcon.setIconCode(technician.isBlank()
                    ? MaterialDesignA.ACCOUNT_CLOCK_OUTLINE : MaterialDesignA.ACCOUNT_OUTLINE);
            LocalDateTime start = ticket.getScheduledDate();
            LocalDateTime end = ticket.getScheduledEndDate();
            String time = start != null ? start.format(TIME_FMT) : "";
            if (start != null && end != null && start.toLocalDate().equals(end.toLocalDate())) {
                time += " – " + end.format(TIME_FMT);
            }
            dateLabel.setText(start != null ? start.format(DATE_FMT) : "Tarih yok");
            timeLabel.setText(time);
            timeLabel.setManaged(!time.isEmpty());
            compactDetails.setText(dateLabel.getText() + "  " + time + "  ·  " + technicianLabel.getText());

            String status = value(ticket.getStatus()).trim().toUpperCase(Locale.ROOT);
            TableUiHelper.applyStatusBadge(statusBadge, status.isEmpty() ? "—" : status, resourceBundle);
            setAccessibleText(customerLabel.getText() + ", " + numberLabel.getText() + ", "
                    + descriptionLabel.getText() + ", " + compactDetails.getText() + ", " + statusBadge.getText());
            setGraphic(card);
        }
    }

    private String filterLabel(TicketFilter filter) {
        return switch (filter) {
            case PENDING_ASSIGNMENT -> resourceBundle.getString("filter.pending_assignment");
            case ACTIVE -> "Aktif işler";
            case OVERDUE -> "48 saati aşan";
            case OPENED_TODAY -> resourceBundle.getString("filter.opened_today");
            case ASSIGNED -> resourceBundle.getString("filter.assigned");
            case IN_PROGRESS -> resourceBundle.getString("filter.in_progress");
            case CLOSED -> resourceBundle.getString("filter.closed");
            case ALL -> resourceBundle.getString("filter.all");
        };
    }

    private boolean matchesCurrentFilter(ServiceTicketDTO ticket) {
        if (!matchesStatusFilter(ticket, currentFilter)) {
            return false;
        }
        if (!hasValidDateRange() || !matchesDateRange(ticket, startDatePicker.getValue(), endDatePicker.getValue())) {
            return false;
        }
        if (selectedSuggestion != null) {
            Long searchId = selectedSuggestion.getId();
            if (selectedSuggestion.getType() == SearchSuggestion.Type.CUSTOMER) {
                return searchId.equals(ticket.getCustomerId());
            }
            return searchId.equals(ticket.getAssignedTechnicianId());
        }
        return matchesSearch(ticket, txtSearch.getText());
    }

    static boolean matchesSearch(ServiceTicketDTO ticket, String query) {
        if (ticket == null || query == null || query.isBlank()) return ticket != null;
        String term = query.trim().toLowerCase(Locale.forLanguageTag("tr-TR"));
        return List.of(
                        ticket.getId() != null ? ticket.getId().toString() : "",
                        value(ticket.getCustomerName()),
                        value(ticket.getDescription()),
                        value(ticket.getNotes()),
                        value(ticket.getTechnicianPrivateNote()),
                        value(ticket.getAssignedTechnicianName()),
                        ticket.getScheduledDate() != null ? ticket.getScheduledDate().toString() : ""
                ).stream()
                .map(text -> text.toLowerCase(Locale.forLanguageTag("tr-TR")))
                .anyMatch(text -> text.contains(term));
    }

    static boolean matchesDateRange(ServiceTicketDTO ticket, LocalDate start, LocalDate end) {
        if (ticket == null) return false;
        LocalDate relevantDate = relevantDate(ticket);
        if (relevantDate == null) return start == null && end == null;
        return (start == null || !relevantDate.isBefore(start))
                && (end == null || !relevantDate.isAfter(end));
    }

    private static LocalDate relevantDate(ServiceTicketDTO ticket) {
        if (ticket.getScheduledDate() != null) return ticket.getScheduledDate().toLocalDate();
        if (ticket.getCompletedAt() != null) return ticket.getCompletedAt().toLocalDate();
        return ticket.getCreatedAt() != null ? ticket.getCreatedAt().toLocalDate() : null;
    }

    private boolean hasValidDateRange() {
        LocalDate start = startDatePicker != null ? startDatePicker.getValue() : null;
        LocalDate end = endDatePicker != null ? endDatePicker.getValue() : null;
        boolean valid = start == null || end == null || !start.isAfter(end);
        updateDateValidationStyle(startDatePicker, valid);
        updateDateValidationStyle(endDatePicker, valid);
        return valid;
    }

    private void updateDateValidationStyle(DatePicker picker, boolean valid) {
        if (picker == null) return;
        if (valid) {
            picker.getStyleClass().remove("input-invalid");
        } else if (!picker.getStyleClass().contains("input-invalid")) {
            picker.getStyleClass().add("input-invalid");
        }
    }

    private static String value(String text) {
        return text != null ? text : "";
    }

    private boolean matchesStatusFilter(ServiceTicketDTO ticket, TicketFilter filter) {
        String status = ticket.getStatus() != null ? ticket.getStatus().trim().toUpperCase(java.util.Locale.ROOT) : "";
        return switch (filter) {
            case PENDING_ASSIGNMENT -> ticket.getAssignedTechnicianId() == null && "PENDING".equals(status);
            case ACTIVE -> isActive(ticket);
            case OVERDUE -> isOverdue(ticket);
            case OPENED_TODAY -> isTodayInBusinessZone(ticket.getCreatedAt());
            case ASSIGNED -> "ASSIGNED".equals(status);
            case IN_PROGRESS -> "IN_PROGRESS".equals(status);
            case CLOSED -> "COMPLETED".equals(status) || "CANCELLED".equals(status);
            case ALL -> true;
        };
    }

    static boolean isActive(ServiceTicketDTO ticket) {
        if (ticket == null) return false;
        String status = ticket.getStatus() == null ? "" : ticket.getStatus().trim();
        return !"COMPLETED".equalsIgnoreCase(status) && !"CANCELLED".equalsIgnoreCase(status);
    }

    static boolean isOverdue(ServiceTicketDTO ticket) {
        if (ticket == null || ticket.getCreatedAt() == null) return false;
        return ("PENDING".equalsIgnoreCase(ticket.getStatus()) || "IN_PROGRESS".equalsIgnoreCase(ticket.getStatus()))
                && ticket.getCreatedAt().isBefore(java.time.LocalDateTime.now().minusHours(48));
    }

    static boolean isPendingUnassigned(ServiceTicketDTO ticket) {
        if (ticket == null || ticket.getAssignedTechnicianId() != null) return false;
        String status = ticket.getStatus() != null ? ticket.getStatus().trim().toUpperCase(java.util.Locale.ROOT) : "";
        return "PENDING".equals(status);
    }

    private List<ServiceTicketDTO> pendingUnassignedTickets() {
        return allTicketsList.stream().filter(ServiceTicketController::isPendingUnassigned).toList();
    }

    private void updateBulkAssignButton() {
        if (btnBulkAssign == null) return;
        int count = pendingUnassignedTickets().size();
        boolean show = SessionManager.isAdmin() && count > 0;
        btnBulkAssign.setVisible(show);
        btnBulkAssign.setManaged(show);
        btnBulkAssign.setText("Toplu atama (" + count + ")");
    }

    private boolean isTodayInBusinessZone(LocalDateTime dateTime) {
        if (dateTime == null) {
            return false;
        }
        LocalDate businessToday = LocalDate.now(BUSINESS_ZONE);
        LocalDate ticketDate = dateTime.atZone(ZoneId.systemDefault())
                .withZoneSameInstant(BUSINESS_ZONE)
                .toLocalDate();
        return ticketDate.equals(businessToday);
    }

    private void applySortOrder() {
        if (sortedList == null) return;
        TicketSort selected = sortComboBox != null ? sortComboBox.getValue() : null;
        if (selected == null && currentFilter == TicketFilter.CLOSED) selected = TicketSort.UPDATED_NEWEST;
        if (selected == null) selected = TicketSort.SCHEDULE_NEWEST;

        Comparator<ServiceTicketDTO> idDescending = Comparator.comparing(
                ServiceTicketDTO::getId, Comparator.nullsLast(Comparator.reverseOrder()));
        Comparator<ServiceTicketDTO> comparator = switch (selected) {
            case SCHEDULE_NEWEST -> Comparator.comparing(
                    ServiceTicketController::relevantDate,
                    Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(idDescending);
            case SCHEDULE_OLDEST -> Comparator.comparing(
                    ServiceTicketController::relevantDate,
                    Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(idDescending);
            case UPDATED_NEWEST -> Comparator.comparing(
                    ServiceTicketDTO::getUpdatedAt,
                    Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(idDescending);
            case TICKET_NUMBER_DESC -> idDescending;
        };
        sortedList.setComparator(comparator);
    }

    private void setupSmartSearch() {
        refreshSearchData();
        String hint = txtSearch.getPromptText();
        txtSearch.setTooltip(new Tooltip(hint));
        txtSearch.promptTextProperty().bind(javafx.beans.binding.Bindings.when(txtSearch.widthProperty().lessThan(275))
                .then("İş ara").otherwise(hint));
        txtSearch.textProperty().addListener((observable, oldValue, newValue) -> {
            selectedSuggestion = null;
            updateFilters();
        });
    }

    public void refreshSearchData() {
        List<SearchSuggestion> suggestions = new ArrayList<>();
        CustomerApi customerApi = RetrofitClient.getClient().create(CustomerApi.class);
        customerApi.getAllCustomers().enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<List<CustomerDTO>> call, Response<List<CustomerDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    for (CustomerDTO customer : response.body()) {
                        suggestions.add(new SearchSuggestion(
                                customer.getId(),
                                customer.getName(),
                                customer.getPhone(),
                                SearchSuggestion.Type.CUSTOMER));
                    }
                    loadTechniciansAndBind(suggestions);
                }
            }

            @Override
            public void onFailure(Call<List<CustomerDTO>> call, Throwable t) {
                loadTechniciansAndBind(suggestions);
            }
        });
    }

    private void loadTechniciansAndBind(List<SearchSuggestion> suggestions) {
        UserApi userApi = RetrofitClient.getClient().create(UserApi.class);
        userApi.getAllUsers().enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<List<UserDTO>> call, Response<List<UserDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    for (UserDTO user : response.body()) {
                        if ("TECHNICIAN".equals(user.getRole())) {
                            suggestions.add(new SearchSuggestion(
                                    user.getId(),
                                    user.getFullName(),
                                    null,
                                    SearchSuggestion.Type.TECHNICIAN));
                        }
                    }
                }
                Platform.runLater(() -> bindAutoComplete(suggestions));
            }

            @Override
            public void onFailure(Call<List<UserDTO>> call, Throwable t) {
                Platform.runLater(() -> bindAutoComplete(suggestions));
            }
        });
    }

    private void bindAutoComplete(List<SearchSuggestion> suggestions) {
        if (autoCompletionBinding != null) {
            autoCompletionBinding.dispose();
        }

        javafx.util.Callback<org.controlsfx.control.textfield.AutoCompletionBinding.ISuggestionRequest, java.util.Collection<SearchSuggestion>> suggestionProvider = param -> {
            String userText = param.getUserText().toLowerCase();
            if (userText.isEmpty()) {
                return suggestions;
            }
            return suggestions.stream()
                    .filter(s -> s.getName().toLowerCase().contains(userText) ||
                            (s.getPhone() != null && s.getPhone().toLowerCase().contains(userText)))
                    .toList();
        };

        autoCompletionBinding = TextFields.bindAutoCompletion(txtSearch, suggestionProvider);
        autoCompletionBinding.setOnAutoCompleted(event -> {
            selectedSuggestion = event.getCompletion();
            updateFilters();
        });
    }

    private void updateFilters() {
        filteredList.setPredicate(this::matchesCurrentFilter);
        updateEmptyState();
    }

    @FXML
    private void handleClearFilters() {
        selectedSuggestion = null;
        txtSearch.clear();
        startDatePicker.setValue(null);
        endDatePicker.setValue(null);
        sortComboBox.getSelectionModel().select(TicketSort.SCHEDULE_NEWEST);
        applySortOrder();
        updateFilters();
    }

    private void setLoading(boolean loading) {
        loadingOverlay.setVisible(loading);
        loadingOverlay.setManaged(loading);
    }

    private void openTicketDetails(ServiceTicketDTO ticket) {
        try {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.messages",
                    new java.util.Locale("tr", "TR"), new UTF8Control());
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/ticket_details.fxml"), bundle);
            javafx.scene.Parent root = loader.load();

            TicketDetailsController controller = loader.getController();
            controller.setTicket(ticket);

            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setTitle("Servis Fişi - " + ticket.getId());
            javafx.scene.Scene scene = ThemeHelper.createDialogScene(root, 900, 700);
            stage.setScene(scene);
            if (ticketsListView.getScene() != null) {
                stage.initOwner(ticketsListView.getScene().getWindow());
            }
            ThemeHelper.configureDialogStage(stage, ticketsListView.getScene().getWindow(),
                    ThemeHelper.DialogProfile.DETAIL);
            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            stage.showAndWait();

            loadTickets();
        } catch (Exception e) {
            e.printStackTrace();
            NotificationHelper.showError("Detay açılamadı: " + e.getMessage());
        }
    }

    @FXML
    private void handleRefresh() {
        loadTickets();
        refreshSearchData();
        NotificationHelper.showInfo("Liste yenilendi");
    }

    @FXML
    private void handleCreateTicket() {
        try {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.messages",
                    new java.util.Locale("tr", "TR"), new UTF8Control());
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/ticket_dialog.fxml"), bundle);
            javafx.scene.Parent root = loader.load();

            TicketDialogController controller = loader.getController();
            controller.setOnSaveSuccess(this::loadTickets);

            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setTitle("Yeni servis işi");
            stage.setScene(ThemeHelper.createDialogScene(root));
            ThemeHelper.configureDialogStage(stage, ticketsListView.getScene().getWindow(),
                    ThemeHelper.DialogProfile.WORKFLOW);
            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            stage.showAndWait();
        } catch (Exception e) {
            e.printStackTrace();
            NotificationHelper.showError("Servis formu açılamadı: " + e.getMessage());
        }
    }

    @FXML
    private void handleBulkAssign() {
        List<ServiceTicketDTO> pending = pendingUnassignedTickets();
        if (pending.isEmpty()) {
            NotificationHelper.showInfo("Atama bekleyen servis fişi bulunmuyor.");
            updateBulkAssignButton();
            return;
        }

        setLoading(true);
        RetrofitClient.getClient().create(UserApi.class).getAllUsers().enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<List<UserDTO>> call, Response<List<UserDTO>> response) {
                Platform.runLater(() -> {
                    setLoading(false);
                    if (!response.isSuccessful() || response.body() == null) {
                        String message = com.pusula.desktop.util.ApiErrorHelper.message(
                                response, "Teknisyenler yüklenemedi.");
                        AlertHelper.showAlert(Alert.AlertType.ERROR, ticketsListView.getScene().getWindow(),
                                "Toplu Atama", message);
                        return;
                    }
                    List<UserDTO> technicians = response.body().stream()
                            .filter(user -> "TECHNICIAN".equals(user.getRole()))
                            .sorted(Comparator.comparing(UserDTO::toString, String.CASE_INSENSITIVE_ORDER))
                            .toList();
                    if (technicians.isEmpty()) {
                        AlertHelper.showAlert(Alert.AlertType.WARNING, ticketsListView.getScene().getWindow(),
                                "Toplu Atama", "Atama yapılabilecek aktif teknisyen bulunamadı.");
                        return;
                    }
                    openBulkAssignDialog(pending, technicians);
                });
            }

            @Override
            public void onFailure(Call<List<UserDTO>> call, Throwable throwable) {
                Platform.runLater(() -> {
                    setLoading(false);
                    AlertHelper.showAlert(Alert.AlertType.ERROR, ticketsListView.getScene().getWindow(),
                            "Toplu Atama", "Teknisyenler yüklenemedi: " + throwable.getMessage());
                });
            }
        });
    }

    private void openBulkAssignDialog(List<ServiceTicketDTO> tickets, List<UserDTO> technicians) {
        try {
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/bulk_assign_tickets_dialog.fxml"));
            javafx.scene.Parent root = loader.load();
            BulkAssignTicketsDialogController controller = loader.getController();
            controller.setup(tickets, technicians);

            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setTitle("Toplu Atama");
            stage.setScene(ThemeHelper.createDialogScene(root, 720, 620));
            stage.initOwner(ticketsListView.getScene().getWindow());
            ThemeHelper.configureDialogStage(stage, ticketsListView.getScene().getWindow(),
                    ThemeHelper.DialogProfile.WORKFLOW);
            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            stage.showAndWait();

            if (controller.isConfirmed()) {
                submitBulkAssignment(controller.getSelectedTicketIds(), controller.getSelectedTechnicianId());
            }
        } catch (Exception exception) {
            AlertHelper.showAlert(Alert.AlertType.ERROR, ticketsListView.getScene().getWindow(),
                    "Toplu Atama", "Toplu atama penceresi açılamadı: " + exception.getMessage());
        }
    }

    private void submitBulkAssignment(List<Long> ticketIds, Long technicianId) {
        setLoading(true);
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.assignTechnicianBulk(new BulkTicketAssignmentRequest(ticketIds, technicianId))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(Call<List<ServiceTicketDTO>> call,
                            Response<List<ServiceTicketDTO>> response) {
                        Platform.runLater(() -> {
                            setLoading(false);
                            if (response.isSuccessful() && response.body() != null) {
                                Map<Long, ServiceTicketDTO> updates = response.body().stream()
                                        .collect(Collectors.toMap(ServiceTicketDTO::getId, Function.identity()));
                                allTicketsList.replaceAll(ticket -> updates.getOrDefault(ticket.getId(), ticket));
                                updateFilters();
                                AlertHelper.showSuccess(ticketsListView.getScene().getWindow(),
                                        "Toplu Atama Tamamlandı",
                                        response.body().size() + " servis fişi teknisyene atandı.");
                            } else {
                                String message = com.pusula.desktop.util.ApiErrorHelper.message(
                                        response, "Servis fişleri atanamadı.");
                                AlertHelper.showAlert(Alert.AlertType.ERROR,
                                        ticketsListView.getScene().getWindow(), "Toplu Atama Başarısız", message);
                                loadTickets();
                            }
                        });
                    }

                    @Override
                    public void onFailure(Call<List<ServiceTicketDTO>> call, Throwable throwable) {
                        Platform.runLater(() -> {
                            setLoading(false);
                            AlertHelper.showAlert(Alert.AlertType.ERROR,
                                    ticketsListView.getScene().getWindow(), "Toplu Atama Başarısız",
                                    "Sunucuya bağlanılamadı: " + throwable.getMessage());
                            loadTickets();
                        });
                    }
                });
    }

    private void loadTickets() {
        setLoading(true);
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.getAllTickets().enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<List<ServiceTicketDTO>> call, Response<List<ServiceTicketDTO>> response) {
                Platform.runLater(() -> {
                    setLoading(false);
                    if (response.isSuccessful() && response.body() != null) {
                        allTicketsList.setAll(response.body());
                        openPendingTicketIfAvailable();
                    } else {
                        NotificationHelper.showError("Fişler yüklenemedi: " + response.code());
                    }
                });
            }

            @Override
            public void onFailure(Call<List<ServiceTicketDTO>> call, Throwable t) {
                Platform.runLater(() -> {
                    setLoading(false);
                    NotificationHelper.showError("Sunucuya bağlanılamadı: " + t.getMessage());
                });
            }
        });
    }
}
