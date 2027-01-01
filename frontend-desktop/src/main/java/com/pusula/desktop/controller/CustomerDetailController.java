package com.pusula.desktop.controller;

import com.pusula.desktop.api.CustomerApi;
import com.pusula.desktop.api.MaintenanceApi;
import com.pusula.desktop.api.MaintenanceApi.Unit;
import com.pusula.desktop.api.ServiceTicketApi;
import com.pusula.desktop.api.UserApi;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.dto.CustomerWhatsAppConsentDTO;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.dto.WarrantyCard;
import com.pusula.desktop.dto.UpdateCustomerWhatsAppConsentRequest;
import com.pusula.desktop.dto.UserDTO;
import com.pusula.desktop.dto.WhatsAppConsentSource;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.AlertHelper;
import com.pusula.desktop.util.CustomerHistoryPdf;
import com.pusula.desktop.util.NotificationHelper;
import com.pusula.desktop.util.ApiErrorHelper;
import com.pusula.desktop.util.SessionManager;
import com.pusula.desktop.util.WhatsAppHelper;
import com.pusula.desktop.util.TableUiHelper;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.paint.Color;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Modality;
import javafx.util.converter.LocalDateStringConverter;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignW;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class CustomerDetailController {

    @FXML
    private TextField nameField;

    @FXML
    private TextField phoneField;

    @FXML
    private TextField addressField;

    @FXML
    private Button btnWhatsApp;

    @FXML private TabPane detailTabs;
    @FXML private Tab historyTab;
    @FXML private Tab maintenanceTab;
    private CustomerMaintenancePane maintenancePane;
    @FXML private Tab balanceTab;
    private CustomerBalancePane balancePane;
    @FXML private Button newTicket;
    @FXML private Button weekRange;
    @FXML private Button monthRange;
    @FXML private Button yearRange;
    @FXML private Button historyPdf;
    private final javafx.beans.property.BooleanProperty exporting = new javafx.beans.property.SimpleBooleanProperty();
    @FXML private ComboBox<CustomerDevice> historyDevice;
    @FXML private TableColumn<ServiceTicketDTO, String> colDevice;
    private Map<Long, CustomerDevice> devices = Map.of();
    private List<Unit> equipment = List.of();
    private Call<List<Unit>> equipmentRequest;
    private boolean rebuildingDevices;
    @FXML private TextField historySearch;
    @FXML private DatePicker historyStart;
    @FXML private DatePicker historyEnd;
    @FXML private Button clearHistoryFilters;

    private static final DateTimeFormatter HISTORY_DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu");
    private static final PseudoClass INVALID_RANGE = PseudoClass.getPseudoClass("invalid-range");
    private final ObservableList<ServiceTicketDTO> allHistory = FXCollections.observableArrayList();
    private final FilteredList<ServiceTicketDTO> filteredHistory = new FilteredList<>(allHistory);
    private final Label historyPlaceholder = new Label();
    private String historyMessage = "İşlem geçmişi yükleniyor…";
    @FXML private Tab consentTab;
    private Call<List<ServiceTicketDTO>> historyRequest;
    @FXML private VBox warrantyPane;
    @FXML private Button btnRetailSales;
    @FXML private Button btnWarrantyTracker;
    @FXML private void openWarrantyTracker(){if(currentCustomer!=null && SessionManager.isAdmin())CustomerWarrantyDialog.open(nameField.getScene().getWindow(),currentCustomer.getId());}
    @FXML private void openRetailSales(){if(currentCustomer!=null) RetailSalesDialog.open(nameField.getScene().getWindow(),currentCustomer.getId(),null,()->loadServiceHistory(currentCustomer.getId()));}

    @FXML
    private Label whatsappConsentStatusLabel;

    @FXML
    private Label whatsappConsentDetailLabel;

    @FXML
    private ComboBox<ConsentSourceOption> whatsappConsentSourceCombo;

    @FXML
    private Button btnGrantWhatsAppConsent;

    @FXML
    private Button btnRevokeWhatsAppConsent;

    @FXML
    private ProgressIndicator whatsappConsentProgress;

    @FXML
    private TableView<ServiceTicketDTO> historyTable;

    @FXML
    private TableColumn<ServiceTicketDTO, LocalDate> colDate;

    @FXML
    private TableColumn<ServiceTicketDTO, ServiceTicketDTO> colIssue;

    @FXML
    private TableColumn<ServiceTicketDTO, String> colStatus;

    @FXML
    private TableColumn<ServiceTicketDTO, String> colTechnician;

    @FXML
    private TableColumn<ServiceTicketDTO, Void> colHistoryActions;

    private CustomerDTO currentCustomer;
    private Runnable onSaveSuccess;
    private java.util.ResourceBundle resourceBundle;
    private final java.util.Map<Long, String> technicianMap = new java.util.HashMap<>();
    private CustomerWhatsAppConsentDTO whatsappConsent;
    private boolean whatsappConsentBusy;
    private static final DateTimeFormatter CONSENT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    @FXML
    public void initialize() {
        // Load resource bundle
        resourceBundle = java.util.ResourceBundle.getBundle("i18n.messages",
                java.util.Locale.of("tr", "TR"), new com.pusula.desktop.util.UTF8Control());
        setupWhatsAppButton();
        setupWhatsAppConsentControls();
        setupTable();
        if (canReadHistory()) {
            maintenancePane = new CustomerMaintenancePane(() -> {
                if (currentCustomer != null && canReadHistory()) loadServiceHistory(currentCustomer.getId());
            }, this::showDeviceHistory);
            maintenanceTab.setContent(maintenancePane);
        } else {
            detailTabs.getTabs().remove(maintenanceTab);
        }
        if (CustomerBalancePane.allowed()) {
            balancePane = new CustomerBalancePane();
            balanceTab.setContent(balancePane);
            balanceTab.setOnSelectionChanged(event -> {
                if (balanceTab.isSelected() && currentCustomer != null) balancePane.load(currentCustomer.getId());
                else balancePane.reset();
            });
        } else {
            detailTabs.getTabs().remove(balanceTab);
        }
    }

    private void setupWhatsAppConsentControls() {
        if (!SessionManager.isAdmin()) {
            detailTabs.getTabs().remove(consentTab);
            return;
        }

        whatsappConsentSourceCombo.setItems(
                FXCollections.observableArrayList(
                        sourceOption(
                                WhatsAppConsentSource.WRITTEN_FORM,
                                "customer.whatsapp_consent.source.written"),
                        sourceOption(
                                WhatsAppConsentSource.VERBAL_CONFIRMATION,
                                "customer.whatsapp_consent.source.verbal"),
                        sourceOption(
                                WhatsAppConsentSource.DIGITAL_FORM,
                                "customer.whatsapp_consent.source.digital"),
                        sourceOption(
                                WhatsAppConsentSource.WHATSAPP_CONVERSATION,
                                "customer.whatsapp_consent.source.whatsapp"),
                        sourceOption(
                                WhatsAppConsentSource.OTHER,
                                "customer.whatsapp_consent.source.other")));
        whatsappConsentSourceCombo.valueProperty().addListener((observable, oldValue, newValue) ->
                updateWhatsAppConsentActions());
        setWhatsAppConsentBusy(false);
        renderWhatsAppConsent(null);
    }

    private ConsentSourceOption sourceOption(WhatsAppConsentSource source, String key) {
        return new ConsentSourceOption(source, resourceBundle.getString(key));
    }

    private void setupWhatsAppButton() {
        FontIcon icon = FontIcon.of(MaterialDesignW.WHATSAPP, 16);
        icon.setIconColor(Color.WHITE);
        btnWhatsApp.setGraphic(icon);
        btnWhatsApp.setTooltip(new Tooltip("WhatsApp"));
    }

    private void setupHistoryFilters() {
        SortedList<ServiceTicketDTO> sorted = new SortedList<>(filteredHistory);
        sorted.comparatorProperty().bind(historyTable.comparatorProperty());
        historyTable.setItems(sorted);
        historyTable.setPlaceholder(historyPlaceholder);
        historyTable.setTooltip(new Tooltip(resourceBundle.getString("customer.history.hint")));
        historyPdf.setVisible(canExportHistory());
        historyPdf.setManaged(historyPdf.isVisible());
        historyPdf.disableProperty().bind(Bindings.isEmpty(sorted).or(exporting));
        String title = historyTab.getText();
        historyTab.textProperty().bind(Bindings.createStringBinding(() -> {
            int total = allHistory.size();
            int count = filteredHistory.size();
            if (total == 0) return title;
            return title + " · " + (count == total ? Integer.toString(total) : count + "/" + total);
        }, allHistory, filteredHistory));

        DateTimeFormatter input = DateTimeFormatter.ofPattern("d.M.uuuu").withResolverStyle(ResolverStyle.STRICT);
        for (DatePicker picker : List.of(historyStart, historyEnd)) {
            picker.setConverter(new LocalDateStringConverter(HISTORY_DATE, input));
            picker.valueProperty().addListener((obs, before, after) -> applyHistoryFilters());
        }
        weekRange.setOnAction(event -> setPeriod(7));
        monthRange.setOnAction(event -> setPeriod(30));
        yearRange.setOnAction(event -> setPeriod(0));
        String searchPrompt = historySearch.getPromptText();
        historySearch.promptTextProperty().bind(Bindings.when(historySearch.widthProperty().lessThan(300))
                .then("Servis ara").otherwise(searchPrompt));
        historyDevice.setValue(CustomerDevice.ALL);
        historyDevice.valueProperty().addListener((obs, before, after) -> {
            historyDevice.setTooltip(after == null ? null : new Tooltip(after.label()));
            if (!rebuildingDevices) applyHistoryFilters();
        });
        historySearch.textProperty().addListener((obs, before, after) -> applyHistoryFilters());
        clearHistoryFilters.disableProperty().bind(historySearch.textProperty().isEmpty()
                .and(historyStart.valueProperty().isNull()).and(historyEnd.valueProperty().isNull())
                .and(historyDevice.valueProperty().isEqualTo(CustomerDevice.ALL)));
        applyHistoryFilters();
    }

    private void setPeriod(int days) {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Europe/Istanbul"));
        historyStart.setValue(days == 0 ? today.withDayOfYear(1) : today.minusDays(days - 1L));
        historyEnd.setValue(days == 0 ? today.withDayOfYear(today.lengthOfYear()) : today);
    }

    private String technicianName(ServiceTicketDTO ticket) {
        String name = ticket.getAssignedTechnicianName();
        if (name == null || name.isBlank()) name = technicianMap.get(ticket.getAssignedTechnicianId());
        return name == null || name.isBlank() ? "Atanmamış" : name;
    }

    private void applyHistoryFilters() {
        CustomerHistoryFilter filter = new CustomerHistoryFilter(
                historySearch.getText(), historyStart.getValue(), historyEnd.getValue());
        historyStart.pseudoClassStateChanged(INVALID_RANGE, !filter.validRange());
        historyEnd.pseudoClassStateChanged(INVALID_RANGE, !filter.validRange());
        CustomerDevice device = historyDevice.getValue() == null ? CustomerDevice.ALL : historyDevice.getValue();
        filteredHistory.setPredicate(!filter.active() && device == CustomerDevice.ALL ? null
                : ticket -> device.matches(ticket) && filter.matches(ticket, technicianName(ticket),
                        TableUiHelper.translateStatus(ticket.getStatus(), resourceBundle)));

        if (!filter.validRange()) {
            historyPlaceholder.setText("Başlangıç tarihi bitiş tarihinden sonra olamaz.");
        } else {
            historyPlaceholder.setText(allHistory.isEmpty() ? historyMessage : "Filtrelere uygun servis kaydı bulunamadı.");
        }
    }

    @FXML
    private void clearHistoryFilters() {
        historySearch.clear();
        historyStart.setValue(null);
        historyEnd.setValue(null);
        historyDevice.setValue(CustomerDevice.ALL);
    }

    void setServiceHistory(List<ServiceTicketDTO> tickets) {
        historyMessage = "Henüz servis kaydı yok.";
        allHistory.setAll(tickets);
        rebuildDevices();
    }

    private boolean canReadHistory() {
        return SessionManager.isAdmin() && SessionManager.hasFeature("SERVICE_TICKETS");
    }

    private void showDeviceHistory(Long id) {
        if (!canReadHistory() || !devices.containsKey(id)) return;
        clearHistoryFilters();
        historyDevice.setValue(devices.get(id));
        detailTabs.getSelectionModel().select(historyTab);
        historyTable.scrollTo(0);
    }

    private void loadEquipment(Long customerId) {
        if (!canReadHistory() || maintenancePane == null || customerId == null) return;
        if (equipmentRequest != null) equipmentRequest.cancel();
        maintenancePane.message("Bakım bilgileri yükleniyor…");
        long revision = SessionManager.getSupportRevision();
        equipmentRequest = RetrofitClient.getClient().create(MaintenanceApi.class).customerUnits(customerId);
        equipmentRequest.enqueue(new Callback<>() {
            @Override public void onResponse(Call<List<Unit>> call, Response<List<Unit>> response) {
                finish(call, response.isSuccessful() ? response.body() : null);
            }

            @Override public void onFailure(Call<List<Unit>> call, Throwable error) {
                finish(call, null);
            }

            private void finish(Call<List<Unit>> call, List<Unit> data) {
                Platform.runLater(() -> {
                    if (call != equipmentRequest || revision != SessionManager.getSupportRevision()
                            || !canReadHistory()) return;
                    equipmentRequest = null;
                    setEquipment(data == null ? List.of() : data.stream()
                            .filter(unit -> unit != null && unit.id() != null && customerId.equals(unit.customerId())).toList());
                    if (data == null) maintenancePane.message("Bakım bilgileri yüklenemedi. Yeniden deneyin.");
                });
            }
        });
    }

    void setEquipment(List<Unit> units) {
        equipment = List.copyOf(units);
        rebuildDevices();
        if (maintenancePane != null) {
            maintenancePane.render(currentCustomer, equipment);
            int count = CustomerMaintenancePane.reminderCount(equipment);
            maintenanceTab.setText(count == 0 ? "Bakım" : "Bakım · " + count);
        }
    }

    private void rebuildDevices() {
        CustomerDevice previous = historyDevice.getValue();
        devices = CustomerDevice.index(equipment, allHistory);
        boolean visible = canReadHistory() && !devices.isEmpty();
        rebuildingDevices = true;
        try {
            historyDevice.getItems().setAll(CustomerDevice.ALL);
            historyDevice.getItems().addAll(devices.values());
            if (allHistory.stream().anyMatch(row -> row.getEquipmentId() == null)) {
                historyDevice.getItems().add(CustomerDevice.MISSING);
            }
            CustomerDevice selection = previous == null || previous.id() == null
                    ? previous : devices.get(previous.id());
            historyDevice.setValue(visible && selection != null && historyDevice.getItems().contains(selection)
                    ? selection : CustomerDevice.ALL);
            historyDevice.setVisible(visible);
            historyDevice.setManaged(visible);
            colDevice.setVisible(visible);
        } finally {
            rebuildingDevices = false;
        }
        applyHistoryFilters();
        historyTable.refresh();
    }

    private String deviceName(ServiceTicketDTO ticket) {
        return CustomerDevice.display(devices, ticket.getEquipmentId());
    }

    private void setupTable() {
        TableUiHelper.fitColumnsWhenPossible(historyTable);
        setupHistoryFilters();
        colDate.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(CustomerHistoryFilter.dateOf(cell.getValue())));
        colDate.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty ? null : date == null ? "—" : HISTORY_DATE.format(date));
            }
        });
        colIssue.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        colIssue.setComparator(Comparator.comparing(ServiceTicketDTO::getDescription,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        colIssue.setCellFactory(column -> new TableCell<>() {
            private final Label number = new Label();
            private final Tooltip detail = new Tooltip();
            {
                number.getStyleClass().add("history-number");
                number.setMinWidth(Label.USE_PREF_SIZE);
                setGraphicTextGap(8);
            }
            @Override
            protected void updateItem(ServiceTicketDTO ticket, boolean empty) {
                super.updateItem(ticket, empty);
                if (empty || ticket == null) {
                    setText(null);
                    setGraphic(null);
                    setTooltip(null);
                    return;
                }
                number.setText(ticket.getId() == null ? "" : "#" + ticket.getId());
                setGraphic(ticket.getId() == null ? null : number);
                setText(ticket.getDescription());
                detail.setText((number.getText() + " " + java.util.Objects.toString(ticket.getDescription(), "")).strip());
                setTooltip(detail);
            }
        });

        colDevice.setCellValueFactory(cell -> new SimpleStringProperty(deviceName(cell.getValue())));
        colDevice.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                setText(empty ? null : name);
                setTooltip(empty || name == null ? null : new Tooltip(name));
            }
        });

        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));
        colStatus.setCellFactory(column -> new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                } else {
                    TableUiHelper.applyStatusBadge(badge, status, resourceBundle);
                    setGraphic(badge);
                }
            }
        });

        colTechnician.setCellValueFactory(cell -> new SimpleStringProperty(technicianName(cell.getValue())));
        colHistoryActions.setCellFactory(column -> new TableCell<>() {
            private final Button detailButton = new Button("Aç");
            {
                detailButton.getStyleClass().addAll("button-sm", "button-secondary");
                detailButton.setOnAction(event -> {
                    ServiceTicketDTO ticket = getTableRow() != null ? getTableRow().getItem() : null;
                    if (ticket != null) openTicketDetails(ticket);
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : detailButton);
            }
        });
        historyTable.setRowFactory(table -> {
            javafx.scene.control.TableRow<ServiceTicketDTO> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) openTicketDetails(row.getItem());
            });
            return row;
        });
    }

    private void loadTechnicians() {
        var customer = currentCustomer;
        long revision = SessionManager.getSupportRevision();
        UserApi api = RetrofitClient.getClient().create(UserApi.class);
        api.getTechnicians().enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<List<UserDTO>> call, Response<List<UserDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> {
                        if (customer != currentCustomer || revision != SessionManager.getSupportRevision()) return;
                        for (UserDTO user : response.body()) {
                            technicianMap.put(user.getId(), user.getFullName());
                        }
                        applyHistoryFilters();
                        historyTable.refresh();
                    });
                }
            }

            @Override
            public void onFailure(Call<List<UserDTO>> call, Throwable t) {
                System.err.println("Failed to load technicians: " + t.getMessage());
            }
        });
    }

    private boolean canExportHistory() {
        return canReadHistory() && SessionManager.hasFeature("SERVICE_PDF_EXPORT");
    }

    List<CustomerHistoryPdf.Row> reportRows() {
        return historyTable.getItems().stream().map(ticket -> new CustomerHistoryPdf.Row(
                CustomerHistoryFilter.dateOf(ticket), ticket.getId(), ticket.getDescription(), deviceName(ticket),
                TableUiHelper.translateStatus(ticket.getStatus(), resourceBundle), technicianName(ticket))).toList();
    }

    @FXML
    private void exportHistory() {
        if (!canExportHistory() || currentCustomer == null || historyPdf.isDisabled()) return;
        var owner = historyTable.getScene().getWindow();
        var customer = currentCustomer;
        long revision = SessionManager.getSupportRevision();
        var chooser = new FileChooser();
        chooser.setTitle("Servis geçmişini kaydet");
        chooser.setInitialFileName("servis-gecmisi-" + customer.getId() + "-" + LocalDate.now() + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF belgesi", "*.pdf"));
        var chosen = chooser.showSaveDialog(owner);
        if (chosen == null || customer != currentCustomer || revision != SessionManager.getSupportRevision()) return;
        var path = chosen.toPath();
        if (!chosen.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
            path = path.resolveSibling(chosen.getName() + ".pdf");
            if (java.nio.file.Files.exists(path) && !AlertHelper.showConfirmation(owner, "Dosyayı değiştir",
                    path.getFileName() + " zaten var. Üzerine yazılsın mı?")) return;
        }
        var target = path;
        var rows = reportRows();
        if (rows.isEmpty()) return;
        String name = customer.getName();
        LocalDate start = historyStart.getValue(), end = historyEnd.getValue();
        var task = new javafx.concurrent.Task<Void>() {
            @Override protected Void call() throws java.io.IOException {
                CustomerHistoryPdf.write(target, name, start, end, rows);
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            exporting.set(false);
            if (revision == SessionManager.getSupportRevision()) {
                NotificationHelper.showSuccess(rows.size() + " servis kaydı PDF olarak kaydedildi.");
            }
        });
        task.setOnFailed(event -> {
            exporting.set(false);
            if (owner.isShowing() && revision == SessionManager.getSupportRevision()) {
                AlertHelper.showAlert(Alert.AlertType.ERROR, owner, "PDF kaydedilemedi",
                        "Dosya açıksa kapatıp yeniden deneyin veya farklı bir konum seçin.");
            }
        });
        exporting.set(true);
        Thread.startVirtualThread(task);
    }

    private boolean canCreateTicket() {
        return currentCustomer != null && currentCustomer.getId() != null
                && SessionManager.hasFeature("SERVICE_TICKETS")
                && (SessionManager.isAdmin() || SessionManager.isTechnician());
    }

    @FXML
    private void createCustomerTicket() {
        if (!canCreateTicket()) return;
        CustomerDTO customer = currentCustomer;
        try {
            TicketDialogController.showNew(nameField.getScene().getWindow(), customer,
                    List.copyOf(devices.values()), historyDevice.getValue(), () -> {
                if (customer != currentCustomer) return;
                NotificationHelper.showSuccess("Servis fişi oluşturuldu.");
                if (canReadHistory()) {
                    detailTabs.getSelectionModel().select(historyTab);
                    clearHistoryFilters();
                    loadServiceHistory(customer.getId());
                }
            });
        } catch (java.io.IOException exception) {
            AlertHelper.showAlert(Alert.AlertType.ERROR, nameField.getScene().getWindow(),
                    "Yeni servis", "Servis formu açılamadı.");
        }
    }

    public void setCustomer(CustomerDTO customer) {
        if (balancePane != null) balancePane.reset();
        technicianMap.clear();
        this.currentCustomer = customer;
        newTicket.setVisible(canCreateTicket());
        newTicket.setManaged(newTicket.isVisible());
        if (historyRequest != null) historyRequest.cancel();
        historyRequest = null;
        if (equipmentRequest != null) equipmentRequest.cancel();
        equipmentRequest = null;
        detailTabs.getSelectionModel().select(historyTab);
        allHistory.clear();
        setEquipment(List.of());
        historyMessage = "İşlem geçmişi yükleniyor…";
        clearHistoryFilters();
        applyHistoryFilters();
        boolean salesAllowed = customer!=null && SessionManager.isAdmin() && SessionManager.hasFeature("COMMERCIAL_DEVICES");
        btnRetailSales.setVisible(salesAllowed);btnRetailSales.setManaged(salesAllowed);
        boolean trackerAllowed=customer!=null && SessionManager.isAdmin() && SessionManager.hasFeature("CUSTOMER_MANAGEMENT");
        btnWarrantyTracker.setVisible(trackerAllowed);btnWarrantyTracker.setManaged(trackerAllowed);
        warrantyPane.getChildren().setAll(new Label("Garantiler yükleniyor…"));
        if (customer != null) {
            nameField.setText(customer.getName());
            phoneField.setText(customer.getPhone());
            addressField.setText(customer.getAddress());
            if (canReadHistory()) loadTechnicians();
            loadServiceHistory(customer.getId());
            if (SessionManager.isAdmin()) loadWhatsAppConsent(customer.getId());
        }
    }

    private void loadWhatsAppConsent(Long customerId) {
        setWhatsAppConsentBusy(true);
        CustomerApi api = RetrofitClient.getClient().create(CustomerApi.class);
        api.getWhatsAppConsent(customerId).enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<CustomerWhatsAppConsentDTO> call,
                    Response<CustomerWhatsAppConsentDTO> response) {
                Platform.runLater(() -> {
                    setWhatsAppConsentBusy(false);
                    if (response.isSuccessful() && response.body() != null) {
                        renderWhatsAppConsent(response.body());
                    } else {
                        renderWhatsAppConsentError();
                    }
                });
            }

            @Override
            public void onFailure(Call<CustomerWhatsAppConsentDTO> call, Throwable throwable) {
                Platform.runLater(() -> {
                    setWhatsAppConsentBusy(false);
                    renderWhatsAppConsentError();
                });
            }
        });
    }

    private void renderWhatsAppConsent(CustomerWhatsAppConsentDTO consent) {
        whatsappConsent = consent;
        whatsappConsentStatusLabel.getStyleClass().removeAll(
                "status-badge-pending", "status-badge-completed", "status-badge-cancelled");

        if (consent == null) {
            whatsappConsentStatusLabel.setText(
                    resourceBundle.getString("customer.whatsapp_consent.status.not_granted"));
            whatsappConsentStatusLabel.getStyleClass().add("status-badge-pending");
            whatsappConsentDetailLabel.setText(
                    resourceBundle.getString("customer.whatsapp_consent.not_granted_hint"));
        } else if (consent.optedIn()) {
            whatsappConsentStatusLabel.setText(
                    resourceBundle.getString("customer.whatsapp_consent.status.granted"));
            whatsappConsentStatusLabel.getStyleClass().add("status-badge-completed");
            whatsappConsentDetailLabel.setText(consentDetail(consent));
        } else if (consent.optedOutAt() != null) {
            whatsappConsentStatusLabel.setText(
                    resourceBundle.getString("customer.whatsapp_consent.status.revoked"));
            whatsappConsentStatusLabel.getStyleClass().add("status-badge-cancelled");
            whatsappConsentDetailLabel.setText(consentDetail(consent));
        } else {
            whatsappConsentStatusLabel.setText(
                    resourceBundle.getString("customer.whatsapp_consent.status.not_granted"));
            whatsappConsentStatusLabel.getStyleClass().add("status-badge-pending");
            whatsappConsentDetailLabel.setText(
                    resourceBundle.getString("customer.whatsapp_consent.not_granted_hint"));
        }
        updateWhatsAppConsentActions();
    }

    private void renderWhatsAppConsentError() {
        whatsappConsent = null;
        whatsappConsentStatusLabel.getStyleClass().removeAll(
                "status-badge-pending", "status-badge-completed", "status-badge-cancelled");
        whatsappConsentStatusLabel.getStyleClass().add("status-badge-cancelled");
        whatsappConsentStatusLabel.setText(
                resourceBundle.getString("customer.whatsapp_consent.status.unavailable"));
        whatsappConsentDetailLabel.setText(
                resourceBundle.getString("customer.whatsapp_consent.load_failed"));
        updateWhatsAppConsentActions();
    }

    private String consentDetail(CustomerWhatsAppConsentDTO consent) {
        java.util.List<String> details = new java.util.ArrayList<>();
        if (consent.source() != null) {
            details.add(
                    format(
                            "customer.whatsapp_consent.source_detail",
                            sourceLabel(consent.source())));
        }
        if (consent.optedInAt() != null) {
            details.add(format("customer.whatsapp_consent.granted_at",
                    consent.optedInAt().format(CONSENT_DATE_FORMAT)));
        }
        if (consent.optedOutAt() != null) {
            details.add(format("customer.whatsapp_consent.revoked_at",
                    consent.optedOutAt().format(CONSENT_DATE_FORMAT)));
        }
        return String.join("  ·  ", details);
    }

    private String sourceLabel(WhatsAppConsentSource source) {
        return switch (source) {
            case WRITTEN_FORM ->
                    resourceBundle.getString("customer.whatsapp_consent.source.written");
            case VERBAL_CONFIRMATION ->
                    resourceBundle.getString("customer.whatsapp_consent.source.verbal");
            case DIGITAL_FORM ->
                    resourceBundle.getString("customer.whatsapp_consent.source.digital");
            case WHATSAPP_CONVERSATION ->
                    resourceBundle.getString("customer.whatsapp_consent.source.whatsapp");
            case OTHER -> resourceBundle.getString("customer.whatsapp_consent.source.other");
        };
    }

    private String format(String key, Object... values) {
        return MessageFormat.format(resourceBundle.getString(key), values);
    }

    private void setWhatsAppConsentBusy(boolean busy) {
        whatsappConsentBusy = busy;
        whatsappConsentProgress.setVisible(busy);
        whatsappConsentProgress.setManaged(busy);
        updateWhatsAppConsentActions();
    }

    private void updateWhatsAppConsentActions() {
        if (!SessionManager.isAdmin()) return;
        boolean optedIn = whatsappConsent != null && whatsappConsent.optedIn();
        btnGrantWhatsAppConsent.setDisable(whatsappConsentBusy || optedIn
                || whatsappConsentSourceCombo.getValue() == null);
        btnRevokeWhatsAppConsent.setDisable(whatsappConsentBusy || !optedIn);
        whatsappConsentSourceCombo.setDisable(whatsappConsentBusy || optedIn);
    }

    @FXML
    private void handleGrantWhatsAppConsent() {
        if (!SessionManager.isAdmin() || currentCustomer == null || whatsappConsentBusy) return;
        ConsentSourceOption selected = whatsappConsentSourceCombo.getValue();
        if (selected == null) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, nameField.getScene().getWindow(),
                    resourceBundle.getString("customer.whatsapp_consent.source_required_title"),
                    resourceBundle.getString("customer.whatsapp_consent.source_required_message"));
            return;
        }
        updateWhatsAppConsent(new UpdateCustomerWhatsAppConsentRequest(true, selected.source()), true);
    }

    @FXML
    private void handleRevokeWhatsAppConsent() {
        if (!SessionManager.isAdmin() || currentCustomer == null || whatsappConsentBusy) return;
        boolean confirmed = AlertHelper.showConfirmation(nameField.getScene().getWindow(),
                resourceBundle.getString("customer.whatsapp_consent.revoke_confirm_title"),
                resourceBundle.getString("customer.whatsapp_consent.revoke_confirm_message"));
        if (confirmed) {
            updateWhatsAppConsent(new UpdateCustomerWhatsAppConsentRequest(false, null), false);
        }
    }

    private void updateWhatsAppConsent(UpdateCustomerWhatsAppConsentRequest request, boolean granting) {
        setWhatsAppConsentBusy(true);
        CustomerApi api = RetrofitClient.getClient().create(CustomerApi.class);
        api.updateWhatsAppConsent(currentCustomer.getId(), request)
                .enqueue(
                        new Callback<>() {
                            @Override
                            public void onResponse(
                                    Call<CustomerWhatsAppConsentDTO> call,
                                    Response<CustomerWhatsAppConsentDTO> response) {
                                Platform.runLater(
                                        () -> {
                                            setWhatsAppConsentBusy(false);
                                            if (response.isSuccessful()
                                                    && response.body() != null) {
                                                renderWhatsAppConsent(response.body());
                                                AlertHelper.showSuccess(
                                                        nameField.getScene().getWindow(),
                                                        resourceBundle.getString(
                                                                "customer.whatsapp_consent.success_title"),
                                                        resourceBundle.getString(
                                                                granting
                                                                        ? "customer.whatsapp_consent.grant_success"
                                                                        : "customer.whatsapp_consent.revoke_success"));
                                            } else {
                                                String message =
                                                        ApiErrorHelper.message(
                                                                response,
                                                                resourceBundle.getString(
                                                                        "customer.whatsapp_consent.update_failed"));
                                                showWhatsAppConsentError(message);
                                            }
                                        });
                            }

                            @Override
                            public void onFailure(
                                    Call<CustomerWhatsAppConsentDTO> call, Throwable throwable) {
                                Platform.runLater(
                                        () -> {
                                            setWhatsAppConsentBusy(false);
                                            showWhatsAppConsentError(
                                                    resourceBundle.getString(
                                                            "customer.whatsapp_consent.update_failed"));
                                        });
                            }
                        });
    }

    private void showWhatsAppConsentError(String message) {
        AlertHelper.showAlert(Alert.AlertType.ERROR, nameField.getScene().getWindow(),
                resourceBundle.getString("customer.whatsapp_consent.error_title"), message);
    }

    private record ConsentSourceOption(WhatsAppConsentSource source, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    public void setOnSaveSuccess(Runnable onSaveSuccess) {
        this.onSaveSuccess = onSaveSuccess;
    }

    private void loadServiceHistory(Long customerId) {
        if (!canReadHistory()) {
            showHistoryError("Servis geçmişini görüntüleme yetkiniz yok.");
            return;
        }
        long revision = SessionManager.getSupportRevision();
        loadEquipment(customerId);
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        if (historyRequest != null) historyRequest.cancel();
        historyRequest = api.getCustomerTickets(customerId);
        historyRequest.enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<List<ServiceTicketDTO>> call, Response<List<ServiceTicketDTO>> response) {
                Platform.runLater(() -> {
                    if (call != historyRequest || revision != SessionManager.getSupportRevision()) return;
                    if (!response.isSuccessful() || response.body() == null) {
                        showHistoryError("İşlem geçmişi yüklenemedi (" + response.code() + ").");
                        return;
                    }
                    List<ServiceTicketDTO> history = response.body();
                    setServiceHistory(history);
                    renderWarranties(history, api);
                });
            }

            @Override
            public void onFailure(Call<List<ServiceTicketDTO>> call, Throwable cause) {
                Platform.runLater(() -> {
                    if (call == historyRequest) showHistoryError("İşlem geçmişi yüklenemedi.");
                });
            }
        });
    }

    private void showHistoryError(String message) {
        historyMessage = message;
        applyHistoryFilters();
        if (allHistory.isEmpty()) warrantyPane.getChildren().setAll(new Label(message));
    }

    private void renderWarranties(List<ServiceTicketDTO> history, ServiceTicketApi api) {
        warrantyPane.getChildren().clear();
        for (ServiceTicketDTO ticket : history) {
            for (WarrantyCard warranty : ticket.getWarrantyCards()) {
                Label title = new Label("#" + ticket.getId() + " · " + warranty.description());
                title.getStyleClass().add("section-heading");
                title.setWrapText(true);
                Label detail = new Label(String.join(" · ",
                        warranty.active() ? "Aktif" : "Süresi dışında",
                        "MANUFACTURER".equals(warranty.provider()) ? "Üretici" : "Servis",
                        warranty.startDate() + " → " + warranty.endDate())
                        + " " + java.util.Objects.toString(warranty.serial(), "")
                        + " " + java.util.Objects.toString(warranty.location(), ""));
                detail.getStyleClass().add("section-caption");
                detail.setWrapText(true);
                VBox row = new VBox(6, title, detail);
                if (warranty.active() && "COMPLETED".equals(ticket.getStatus()) && SessionManager.isAdmin()) {
                    row.getChildren().add(warrantyClaimButton(api, ticket, warranty));
                }
                warrantyPane.getChildren().add(row);
            }
        }
        if (warrantyPane.getChildren().isEmpty()) {
            warrantyPane.getChildren().add(new Label("Kayıtlı garanti yok."));
        }
    }

    private Button warrantyClaimButton(ServiceTicketApi api, ServiceTicketDTO ticket, WarrantyCard warranty) {
        Button button = new Button("Garanti servisi aç");
        button.getStyleClass().add("btn-secondary");
        String key = java.util.UUID.randomUUID().toString();
        button.setOnAction(event -> {
            if (!AlertHelper.showConfirmation(nameField.getScene().getWindow(), "Garanti servisi",
                    warranty.description() + " için servis fişi açılsın mı?")) return;
            button.setDisable(true);
            api.openWarrantyClaim(ticket.getId(), warranty.ref(), key).enqueue(new Callback<>() {
                @Override
                public void onResponse(Call<ServiceTicketDTO> call, Response<ServiceTicketDTO> response) {
                    Platform.runLater(() -> {
                        button.setDisable(false);
                        if (response.isSuccessful() && response.body() != null) {
                            openTicketDetails(response.body());
                        } else {
                            AlertHelper.showAlert(Alert.AlertType.WARNING, nameField.getScene().getWindow(),
                                    "Garanti", "Servis açılamadı. Garantiyi ve yetkiyi kontrol edin.");
                        }
                    });
                }

                @Override
                public void onFailure(Call<ServiceTicketDTO> call, Throwable cause) {
                    Platform.runLater(() -> {
                        button.setDisable(false);
                        AlertHelper.showAlert(Alert.AlertType.WARNING, nameField.getScene().getWindow(),
                                "Garanti", "Bağlantı kurulamadı. Aynı işlem yeniden denenebilir.");
                    });
                }
            });
        });
        return button;
    }

    private void openTicketDetails(ServiceTicketDTO ticket) {
        try {
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/ticket_details.fxml"), resourceBundle);
            javafx.scene.Parent root = loader.load();
            TicketDetailsController controller = loader.getController();
            controller.setTicket(ticket);
            Stage stage = new Stage();
            stage.setTitle("Servis Fişi - " + ticket.getId());
            stage.setScene(com.pusula.desktop.util.ThemeHelper.createDialogScene(root, 900, 720));
            stage.initOwner(historyTable.getScene().getWindow());
            com.pusula.desktop.util.ThemeHelper.configureDialogStage(stage, historyTable.getScene().getWindow(),
                    com.pusula.desktop.util.ThemeHelper.DialogProfile.DETAIL);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();
            if (currentCustomer != null) loadServiceHistory(currentCustomer.getId());
        } catch (Exception exception) {
            AlertHelper.showAlert(Alert.AlertType.ERROR, historyTable.getScene().getWindow(),
                    "Detay açılamadı", exception.getMessage());
        }
    }

    @FXML
    private void handleSave() {
        if (currentCustomer == null)
            return;

        currentCustomer.setName(nameField.getText());
        currentCustomer.setPhone(phoneField.getText());
        currentCustomer.setAddress(addressField.getText());

        CustomerApi api = RetrofitClient.getClient().create(CustomerApi.class);
        api.updateCustomer(currentCustomer.getId(), currentCustomer)
                .enqueue(
                        new Callback<>() {
                            @Override
                            public void onResponse(
                                    Call<CustomerDTO> call, Response<CustomerDTO> response) {
                                if (response.isSuccessful()) {
                                    Platform.runLater(
                                            () -> {
                                                if (onSaveSuccess != null) onSaveSuccess.run();
                                                closeDialog();
                                            });
                                } else {
                                    Platform.runLater(
                                            () ->
                                                    AlertHelper.showAlert(
                                                            Alert.AlertType.ERROR,
                                                            nameField.getScene().getWindow(),
                                                            "Hata",
                                                            "Müşteri bilgileri kaydedilemedi."));
                                }
                            }

                            @Override
                            public void onFailure(Call<CustomerDTO> call, Throwable t) {
                                Platform.runLater(
                                        () ->
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        nameField.getScene().getWindow(),
                                                        "Bağlantı Hatası",
                                                        "Sunucuya bağlanılamadı."));
                            }
                        });
    }

    @FXML
    private void handleCancel() {
        closeDialog();
    }

    @FXML
    private void handleWhatsAppClick() {
        if (currentCustomer != null && phoneField.getText() != null && !phoneField.getText().trim().isEmpty()) {
            WhatsAppHelper.openWhatsApp(phoneField.getText());
        } else {
            AlertHelper.showAlert(Alert.AlertType.WARNING, phoneField.getScene().getWindow(),
                    "Uyarı", "Geçerli bir telefon numarası bulunamadı.");
        }
    }

    private void closeDialog() {
        Stage stage = (Stage) nameField.getScene().getWindow();
        stage.close();
    }
}
