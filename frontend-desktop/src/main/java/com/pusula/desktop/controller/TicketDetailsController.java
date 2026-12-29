package com.pusula.desktop.controller;

import com.pusula.desktop.api.ServiceTicketApi;
import com.pusula.desktop.api.ReportApi;
import com.pusula.desktop.api.UserApi;
import com.pusula.desktop.api.CustomerApi;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.dto.ServiceUsedPartDTO;
import com.pusula.desktop.dto.ServiceTicketExpenseDTO;
import com.pusula.desktop.dto.UserDTO;
import com.pusula.desktop.api.ServiceTicketExpenseApi;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.AlertHelper;
import com.pusula.desktop.util.NotificationService;
import com.pusula.desktop.util.TableUiHelper;
import com.pusula.desktop.util.WhatsAppHelper;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.FlowPane;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import org.kordamp.ikonli.materialdesign2.MaterialDesignM;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;
import org.kordamp.ikonli.materialdesign2.MaterialDesignW;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import com.pusula.desktop.dto.InventoryDTO;
import com.pusula.desktop.dto.AuthRequest;
import com.pusula.desktop.util.UTF8Control;
import java.util.Locale;
import javafx.stage.FileChooser;
import java.io.File;
import java.nio.file.Files;

public class TicketDetailsController {

    @FXML private Button btnSaveNotes;
    @FXML private Button btnAssign;
    @FXML private Label ticketTitle;
    @FXML private Tab partsTab;
    @FXML private Tab expensesTab;

    @FXML
    private Label lblStatus;
    @FXML
    private TextArea txtDescription;
    @FXML
    private TextArea txtNotes;
    @FXML private VBox technicianPrivateNoteBox;
    @FXML private TextArea txtTechnicianPrivateNote;
    @FXML private VBox workProgressBox;
    @FXML private Label lblWorkProgressReason;
    @FXML private Label lblWorkProgressNote;
    @FXML
    private ComboBox<UserDTO> comboTechnician;
    @FXML private DatePicker assignmentDatePicker;
    @FXML private ComboBox<String> assignmentStartTime;
    @FXML private ComboBox<String> assignmentEndTime;
    @FXML
    private TableView<ServiceUsedPartDTO> partsTable;
    @FXML
    private TableColumn<ServiceUsedPartDTO, String> colPartName;
    @FXML
    private TableColumn<ServiceUsedPartDTO, BigDecimal> colQuantity;
    @FXML
    private TableColumn<ServiceUsedPartDTO, BigDecimal> colPrice;
    @FXML
    private TableColumn<ServiceUsedPartDTO, Void> colPartActions;
    @FXML
    private Button btnCompleteService;
    @FXML private Button btnMaintenance;
    @FXML private Label lblJobType;
    @FXML private void editMaintenance(){MaintenanceDialog.edit(btnMaintenance.getScene().getWindow(),currentTicket,this::setTicket);}
    @FXML
    private Button btnCancelService;
    @FXML
    private Button btnAddPart;
    @FXML
    private Button btnEditCompleted;
    @FXML
    private Label lblParentLink;
    @FXML
    private Button btnCreateRecall;
    @FXML
    private Button btnPrintPdf;
    @FXML
    private Label lblCustomerName;
    @FXML
    private Label lblCustomerPhone;
    @FXML
    private Label lblCustomerAddress;
    @FXML
    private Button btnWhatsApp;
    @FXML private FlowPane financialSummary;
    @FXML private Label lblInvoiceTotal;
    @FXML private Label lblPartsTotal;
    @FXML private Label lblLaborFee;
    @FXML private Label lblDiscountAmount;
    @FXML private VBox discountSummaryBox;
    @FXML private Label lblCollectedAmount;
    @FXML private Label lblOutstandingAmount;
    @FXML private Label lblPaymentMethod;
    @FXML private Label lblCompletionDate;
    @FXML private Label lblBillingPartyAmount;
    @FXML private Label lblBillingPartyAmountTitle;

    private java.util.ResourceBundle resourceBundle;

    @FXML private VBox quoteLinePane;
    @FXML private ScrollPane quoteScroll;
    private ServiceTicketDTO currentTicket;

    private void renderQuoteLines() {
        if (!quoteScroll.visibleProperty().isBound()) {
            quoteScroll.visibleProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(quoteLinePane.getChildren()));
            quoteScroll.managedProperty().bind(quoteScroll.visibleProperty());
        }
        quoteLinePane.getChildren().clear();
        if ("COMPLETED".equals(currentTicket.getStatus())
                && com.pusula.desktop.util.SessionManager.isAdmin()) {
            var manual = new Button("Parça, cihaz veya işçilik garantisi kaydet");
            quoteLinePane.getChildren().add(manual);
            manual.setOnAction(
                    e -> {
                        Dialog<Void> dialog = new Dialog<>();
                        dialog.initOwner(manual.getScene().getWindow());
                        dialog.setTitle("Garanti kaydı");
                        var type = new ComboBox<String>();
                        type.getItems().setAll("Cihaz", "Parça", "İşçilik");
                        type.setValue("Cihaz");
                        var name = new TextField();
                        name.setPromptText("Teslim edilen ürün / yapılan işçilik");
                        var picked = new ComboBox<ServiceUsedPartDTO>();
                        picked.getItems().setAll(usedPartsList);
                        picked.setPromptText("Fişte kullanılan parça");
                        picked.setConverter(new javafx.util.StringConverter<>() {
                            public String toString(ServiceUsedPartDTO p){return p==null ? "" : p.getPartName();}
                            public ServiceUsedPartDTO fromString(String s){return null;}
                        });
                        picked.visibleProperty().bind(type.valueProperty().isEqualTo("Parça"));
                        picked.managedProperty().bind(picked.visibleProperty());
                        name.visibleProperty().bind(picked.visibleProperty().not());
                        name.managedProperty().bind(name.visibleProperty());
                        var serial = new TextField();
                        serial.setPromptText("Seri numarası (isteğe bağlı)");
                        var provider = new ComboBox<String>();
                        provider.getItems().setAll("Servis", "Üretici");
                        provider.disableProperty().bind(type.valueProperty().isEqualTo("İşçilik"));
                        serial.disableProperty().bind(type.valueProperty().isEqualTo("İşçilik"));
                        type.valueProperty().addListener((obs,old,kind)->{if("İşçilik".equals(kind)){provider.setValue("Servis");serial.clear();}});
                        provider.setValue("Servis");
                        var months = new TextField();
                        months.setPromptText("Garanti süresi (ay)");
                        var msg = new Label();
                        msg.setWrapText(true);
                        var save = new Button("Garantiyi kaydet");
                        var key = java.util.UUID.randomUUID().toString();
                        var id = currentTicket.getId();
                        dialog.getDialogPane()
                                .setContent(
                                        new VBox(
                                                8,
                                                new Label(
                                                        "Garanti fişin tamamlanma tarihinde"
                                                            + " başlar."),
                                                type,
                                                picked, name,
                                                serial,
                                                provider,
                                                months,
                                                msg,
                                                save));
                        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
                        save.setOnAction(
                                ev -> {
                                    int term;
                                    try {
                                        term = Integer.parseInt(months.getText());
                                        if (term < 1 || term > 600 || ("Parça".equals(type.getValue()) ? picked.getValue()==null : name.getText().isBlank()))
                                            throw new NumberFormatException();
                                    } catch (Exception ex) {
                                        msg.setText("Ürün adı ve geçerli ay girin.");
                                        return;
                                    }
                                    boolean isPart = "Parça".equals(type.getValue()), labor = "İşçilik".equals(type.getValue());
                                    var payload = new java.util.HashMap<String,Object>();
                                    payload.put("kind", isPart ? "PART" : labor ? "LABOR" : "DEVICE");
                                    payload.put("description", isPart ? picked.getValue().getPartName() : name.getText());
                                    if(isPart) payload.put("usedPartId",picked.getValue().getId());
                                    payload.put("serial",labor ? "" : serial.getText());
                                    payload.put("provider",!labor && "Üretici".equals(provider.getValue()) ? "MANUFACTURER":"SERVICE");
                                    payload.put("months",term);
                                    save.setDisable(true);
                                    RetrofitClient.getClient()
                                            .create(ServiceTicketApi.class)
                                            .recordWarranty(
                                                    id,
                                                    key,
                                                    payload)
                                            .enqueue(
                                                    new Callback<>() {
                                                        public void onResponse(
                                                                Call<ServiceTicketDTO> c,
                                                                Response<ServiceTicketDTO> r) {
                                                            Platform.runLater(
                                                                    () -> {
                                                                        save.setDisable(false);
                                                                        if (r.isSuccessful()
                                                                                && r.body()
                                                                                        != null) {
                                                                            if (id.equals(
                                                                                    currentTicket
                                                                                            .getId()))
                                                                                setTicket(r.body());
                                                                            dialog.close();
                                                                        } else
                                                                            msg.setText(
                                                                                    "Kayıt"
                                                                                        + " reddedildi."
                                                                                        + " Yetkiyi,"
                                                                                        + " ürünü"
                                                                                        + " ve seri"
                                                                                        + " numarasını"
                                                                                        + " kontrol"
                                                                                        + " edin.");
                                                                    });
                                                        }

                                                        public void onFailure(
                                                                Call<ServiceTicketDTO> c,
                                                                Throwable t) {
                                                            Platform.runLater(
                                                                    () -> {
                                                                        save.setDisable(false);
                                                                        msg.setText(
                                                                                "Sonuç"
                                                                                    + " doğrulanamadı."
                                                                                    + " Aynı"
                                                                                    + " düğmeyle"
                                                                                    + " yeniden"
                                                                                    + " deneyin.");
                                                                    });
                                                        }
                                                    });
                                });
                        dialog.showAndWait();
                    });
        }
        if (currentTicket.getQuoteLines().isEmpty()) return;
        quoteLinePane.getChildren().add(new Label("Tekliften aktarılan cihaz, parça ve işçilik"));
        for (var line : currentTicket.getQuoteLines()) {
            var label =
                    new Label(
                            ("DEVICE".equals(line.kind())?"Cihaz":"PART".equals(line.kind())?"Parça":"İşçilik")+" · "+line.description()
                                    + " · Planlanan: "
                                    + line.planned()
                                    + " · Kullanılan: "
                                    + (line.used() == null ? "Onay bekliyor" : line.used())
                                    + " · "
                                    + line.amount()
                                    + " ₺");
            label.setWrapText(true);
            quoteLinePane.getChildren().add(label);
            if ("COMPLETED".equals(currentTicket.getStatus())
                    || "CANCELLED".equals(currentTicket.getStatus())
                    || currentTicket.getReopenedAt() != null) continue;
            var qty =
                    new TextField(
                            String.valueOf(line.used() == null ? line.planned() : line.used()));
            qty.setPrefColumnCount(4);
            var serial = new TextField(line.serials());
            serial.setPromptText("Seri numaraları (virgülle)");
            var free = new CheckBox("Garanti kapsamında ücretsiz");
            free.setSelected(line.covered());
            var save = new Button("Kullanımı onayla");
            var row = new FlowPane(7, 5, new Label("Kullanılan adet"), qty);
            if ("DEVICE".equals(line.kind())) row.getChildren().add(serial);
            row.getChildren().addAll(free, save);
            quoteLinePane.getChildren().add(row);
            save.setOnAction(
                    e -> {
                        int n;
                        try {
                            n = Integer.parseInt(qty.getText());
                            if (n < 0 || n > line.planned()) throw new NumberFormatException();
                        } catch (NumberFormatException ex) {
                            AlertHelper.showAlert(
                                    Alert.AlertType.WARNING,
                                    lblStatus.getScene().getWindow(),
                                    "Fiş kalemleri",
                                    "Kullanılan adet geçersiz.");
                            return;
                        }
                        var id = currentTicket.getId();
                        save.setDisable(true);
                        RetrofitClient.getClient()
                                .create(ServiceTicketApi.class)
                                .confirmLine(
                                        id,
                                        line.key(),
                                        java.util.Map.of(
                                                "used",
                                                n,
                                                "covered",
                                                free.isSelected(),
                                                "serials",
                                                java.util.Objects.toString(serial.getText(), "")))
                                .enqueue(
                                        new Callback<>() {
                                            public void onResponse(
                                                    Call<ServiceTicketDTO> c,
                                                    Response<ServiceTicketDTO> r) {
                                                Platform.runLater(
                                                        () -> {
                                                            save.setDisable(false);
                                                            if (r.isSuccessful()
                                                                    && r.body() != null
                                                                    && id.equals(
                                                                            currentTicket
                                                                                    .getId())) {
                                                                setTicket(r.body());
                                                            } else
                                                                AlertHelper.showAlert(
                                                                        Alert.AlertType.WARNING,
                                                                        lblStatus
                                                                                .getScene()
                                                                                .getWindow(),
                                                                        "Fiş kalemleri",
                                                                        "Kullanım kaydedilemedi."
                                                                            + " Adedi ve seri"
                                                                            + " numaralarını"
                                                                            + " kontrol edin.");
                                                        });
                                            }

                                            public void onFailure(
                                                    Call<ServiceTicketDTO> c, Throwable t) {
                                                Platform.runLater(
                                                        () -> {
                                                            save.setDisable(false);
                                                            AlertHelper.showAlert(
                                                                    Alert.AlertType.WARNING,
                                                                    lblStatus
                                                                            .getScene()
                                                                            .getWindow(),
                                                                    "Fiş kalemleri",
                                                                    "Bağlantı kurulamadı. Aynı"
                                                                        + " kullanımı yeniden"
                                                                        + " onaylayabilirsiniz.");
                                                        });
                                            }
                                        });
                    });
        }
    }

    private final ObservableList<ServiceUsedPartDTO> usedPartsList = FXCollections.observableArrayList();

    @FXML
    private VBox timelineContainer;

    @FXML
    private Button btnChangeStatus;

    private Long currentUserId;

    // External Expenses UI
    @FXML
    private TableView<ServiceTicketExpenseDTO> expensesTable;
    @FXML
    private TableColumn<ServiceTicketExpenseDTO, String> colExpenseDescription;
    @FXML
    private TableColumn<ServiceTicketExpenseDTO, String> colExpenseSupplier;
    @FXML
    private TableColumn<ServiceTicketExpenseDTO, BigDecimal> colExpenseAmount;
    @FXML
    private TableColumn<ServiceTicketExpenseDTO, Void> colExpenseActions;
    @FXML
    private Button btnAddExpense;

    private final ObservableList<ServiceTicketExpenseDTO> expensesList = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        // Load resource bundle for localization
        resourceBundle = java.util.ResourceBundle.getBundle("i18n.messages",
                Locale.of("tr", "TR"), new UTF8Control());
        btnWhatsApp.setText("");
        btnWhatsApp.setGraphic(FontIcon.of(MaterialDesignW.WHATSAPP, 16));
        btnWhatsApp.setTooltip(new Tooltip("WhatsApp ile iletişim kur"));
        btnWhatsApp.setAccessibleText("Müşteriyle WhatsApp üzerinden iletişim kur");
        configureAssignmentSchedule();
        showItemCount(partsTab, usedPartsList);
        showItemCount(expensesTab, expensesList);

        colPartName.setCellValueFactory(cellData -> {
            String name = cellData.getValue().getPartName();
            return new javafx.beans.property.SimpleStringProperty(name != null ? name : "-");
        });
        colQuantity.setCellValueFactory(cellData -> {
            BigDecimal qty = cellData.getValue().getQuantityUsed();
            return new javafx.beans.property.SimpleObjectProperty<>(qty);
        });
        colPrice.setCellValueFactory(cellData -> {
            java.math.BigDecimal price = cellData.getValue().getSellingPriceSnapshot();
            return new javafx.beans.property.SimpleObjectProperty<>(price);
        });
        colPrice.setCellFactory(column -> moneyCell());
        colExpenseAmount.setCellFactory(column -> moneyCell());

        partsTable.setItems(usedPartsList);
        configurePartActionColumn();

        // Setup external expenses table
        colExpenseDescription.setCellValueFactory(
                cellData -> new javafx.beans.property.SimpleStringProperty(cellData.getValue().getDescription()));
        colExpenseSupplier.setCellValueFactory(
                cellData ->
                        new javafx.beans.property.SimpleStringProperty(
                                cellData.getValue().getSupplier() != null
                                        ? cellData.getValue().getSupplier()
                                        : "-"));
        colExpenseAmount.setCellValueFactory(
                cellData -> new javafx.beans.property.SimpleObjectProperty<>(cellData.getValue().getAmount()));
        // Compact overflow menu prevents the table action column from clipping on laptops.
        colExpenseActions.setCellFactory(col -> new TableCell<>() {
            private final MenuButton actions = new MenuButton("İşlemler");
            private final MenuItem editItem = new MenuItem("Düzenle");
            private final MenuItem deleteItem = new MenuItem("Sil");
            {
                actions.getItems().addAll(editItem, new SeparatorMenuItem(), deleteItem);
                actions.getStyleClass().addAll("btn-secondary", "button-sm", "action-menu-button");
                editItem.setOnAction(e -> {
                    ServiceTicketExpenseDTO expense = getTableView().getItems().get(getIndex());
                    showExpenseDialog(expense);
                });
                deleteItem.setOnAction(e -> {
                    ServiceTicketExpenseDTO expense = getTableView().getItems().get(getIndex());
                    deleteExpense(expense);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                editItem.setDisable(empty || !canModifyExpenses());
                deleteItem.setDisable(empty || !canModifyExpenses());
                actions.setDisable(empty || !canModifyExpenses());
                setGraphic(empty ? null : actions);
            }
        });
        expensesTable.setItems(expensesList);

        loadTechnicians();

        // Only fetch all users if Admin, to avoid 403 Forbidden for Technicians
        if (com.pusula.desktop.util.SessionManager.isAdmin()) {
            fetchCurrentUser();
        }
    }

    private <T> TableCell<T, BigDecimal> moneyCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(BigDecimal amount, boolean empty) {
                super.updateItem(amount, empty);
                setText(empty || amount == null ? null : formatMoney(amount));
            }
        };
    }

    private void showItemCount(Tab tab, ObservableList<?> items) {
        String title = tab.getText();
        tab.textProperty().bind(Bindings.createStringBinding(
                () -> items.isEmpty() ? title : title + " · " + items.size(), items));
    }

    void configurePartActionColumn() {
        colPartActions.setCellFactory(col -> new TableCell<>() {
            private final Button decreaseBtn = new Button("Azalt");
            private final Button increaseBtn = new Button("Artır");
            private final MenuButton moreBtn = new MenuButton("Diğer");
            private final MenuItem editItem = new MenuItem("Miktarı Düzenle");
            private final MenuItem deleteItem = new MenuItem("Parçayı Sil");
            private final HBox actions = new HBox(5, decreaseBtn, increaseBtn, moreBtn);

            {
                actions.getStyleClass().add("part-row-actions");
                decreaseBtn.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                increaseBtn.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                moreBtn.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                moreBtn.setAccessibleText("Diğer parça işlemleri");
                moreBtn.getItems().addAll(editItem, new SeparatorMenuItem(), deleteItem);
                decreaseBtn.setTooltip(new Tooltip("Miktarı azalt"));
                increaseBtn.setTooltip(new Tooltip("Miktarı artır"));
                decreaseBtn.setAccessibleText("Kullanılan parça miktarını azalt");
                increaseBtn.setAccessibleText("Kullanılan parça miktarını artır");
                decreaseBtn.setOnAction(event -> changePartQuantity(getCurrentPart(), -1));
                increaseBtn.setOnAction(event -> changePartQuantity(getCurrentPart(), 1));
                editItem.setOnAction(event -> editPartQuantity(getCurrentPart()));
                deleteItem.setOnAction(event -> deleteUsedPart(getCurrentPart()));
                actions.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            }

            private ServiceUsedPartDTO getCurrentPart() {
                return getTableRow() != null ? getTableRow().getItem() : null;
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                ServiceUsedPartDTO part = empty ? null : getCurrentPart();
                boolean disabled = part == null || !canModifyParts();
                decreaseBtn.setDisable(disabled || part.getQuantityUsed() == null
                        || part.getQuantityUsed().compareTo(quantityStep(part)) <= 0);
                increaseBtn.setDisable(disabled);
                editItem.setDisable(disabled);
                deleteItem.setDisable(disabled);
                moreBtn.setDisable(disabled);
                setGraphic(part == null ? null : actions);
            }
        });
    }

    private void configureAssignmentSchedule() {
        ObservableList<String> times = FXCollections.observableArrayList();
        for (int hour = 7; hour <= 21; hour++) {
            times.add(String.format("%02d:00", hour));
            if (hour < 21) times.add(String.format("%02d:30", hour));
        }
        assignmentStartTime.setItems(times);
        assignmentEndTime.setItems(FXCollections.observableArrayList(times));
        assignmentDatePicker.setValue(LocalDate.now());
        assignmentStartTime.setValue("09:00");
        assignmentEndTime.setValue("11:00");
    }

    private void fetchCurrentUser() {
        String username = com.pusula.desktop.util.SessionManager.getUsername();
        if (username == null)
            return;

        UserApi api = RetrofitClient.getClient().create(UserApi.class);
        api.getAllUsers().enqueue(new Callback<List<UserDTO>>() {
            @Override
            public void onResponse(Call<List<UserDTO>> call, Response<List<UserDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    for (UserDTO user : response.body()) {
                        if (user.getUsername().equals(username)) {
                            currentUserId = user.getId();
                            Platform.runLater(() -> updateUI()); // Refresh UI with user ID
                            break;
                        }
                    }
                }
            }

            @Override
            public void onFailure(Call<List<UserDTO>> call, Throwable t) {
                // Log error
            }
        });
    }

    public void setTicket(ServiceTicketDTO ticket) {
        this.currentTicket = ticket;
        updateUI();
        loadUsedParts();
        loadTicketHistory();
        loadCustomerInfo();
        loadExpenses();
    }

    private void loadTicketHistory() {
        if (currentTicket == null)
            return;

        com.pusula.desktop.api.AuditLogApi api = RetrofitClient.getClient()
                .create(com.pusula.desktop.api.AuditLogApi.class);
        api.getTicketTimeline(currentTicket.getId())
                .enqueue(
                        new Callback<List<com.pusula.desktop.dto.AuditLogDTO>>() {
                            @Override
                            public void onResponse(
                                    Call<List<com.pusula.desktop.dto.AuditLogDTO>> call,
                                    Response<List<com.pusula.desktop.dto.AuditLogDTO>> response) {
                                if (response.isSuccessful() && response.body() != null) {
                                    Platform.runLater(() -> displayTimeline(response.body()));
                                } else if (response.code() == 403) {
                                    // Technicians may not have access to audit logs, gracefully
                                    // hide timeline
                                    Platform.runLater(
                                            () -> {
                                                if (timelineContainer != null) {
                                                    Label noAccessLabel =
                                                            new Label(
                                                                    "Geçmiş görüntüleme yetkiniz"
                                                                        + " bulunmamaktadır.");
                                                    noAccessLabel
                                                            .getStyleClass()
                                                            .add("empty-state-label");
                                                    timelineContainer
                                                            .getChildren()
                                                            .add(noAccessLabel);
                                                }
                                            });
                                }
                            }

                            @Override
                            public void onFailure(
                                    Call<List<com.pusula.desktop.dto.AuditLogDTO>> call,
                                    Throwable t) {
                                // Silently fail for timeline - don't block ticket details from
                                // opening
                                Platform.runLater(
                                        () -> {
                                            if (timelineContainer != null) {
                                                Label errorLabel = new Label("Geçmiş yüklenemedi.");
                                                errorLabel.getStyleClass().add("empty-state-label");
                                                timelineContainer.getChildren().add(errorLabel);
                                            }
                                        });
                            }
                        });
    }

    private void displayTimeline(List<com.pusula.desktop.dto.AuditLogDTO> logs) {
        if (timelineContainer == null)
            return;
        timelineContainer.getChildren().clear();

        if (logs.isEmpty()) {
            Label emptyLabel = new Label(resourceBundle.getString("timeline.no_events"));
            emptyLabel.getStyleClass().add("empty-state-label");
            timelineContainer.getChildren().add(emptyLabel);
            return;
        }

        for (com.pusula.desktop.dto.AuditLogDTO log : logs) {
            timelineContainer.getChildren().add(createTimelineEntry(log));
        }
    }

    private javafx.scene.Node createTimelineEntry(com.pusula.desktop.dto.AuditLogDTO log) {
        VBox entry = new VBox(5);
        entry.getStyleClass().add("timeline-entry-card");

        // Header: timestamp and user
        HBox header = new HBox(10);
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        Label timeLabel = new Label(formatTimestamp(log.getTimestamp()), FontIcon.of(MaterialDesignC.CLOCK_OUTLINE, 16));
        timeLabel.getStyleClass().add("timeline-time");

        Label userLabel = new Label(log.getUserName() != null ? log.getUserName() : "Sistem",
                FontIcon.of(MaterialDesignA.ACCOUNT_OUTLINE, 16));
        userLabel.getStyleClass().add("timeline-user");

        header.getChildren().addAll(timeLabel, userLabel);

        // Description
        Label descLabel =
                new Label(translateAction(log.getActionType()) + ": " + log.getDescription());
        descLabel.setWrapText(true);
        descLabel.getStyleClass().add("timeline-description");

        entry.getChildren().addAll(header, descLabel);

        // Old/New values if present
        if (log.getOldValue() != null || log.getNewValue() != null) {
            HBox values = new HBox(20);
            values.getStyleClass().add("timeline-values");

            if (log.getOldValue() != null && !log.getOldValue().isEmpty()) {
                VBox oldBox = new VBox(3);
                Label oldLabel = new Label("Öncesi:");
                oldLabel.getStyleClass().add("timeline-meta");
                Label oldValueLabel = new Label(log.getOldValue());
                oldValueLabel.setWrapText(true);
                oldValueLabel.getStyleClass().add("timeline-before");
                oldBox.getChildren().addAll(oldLabel, oldValueLabel);
                values.getChildren().add(oldBox);
            }

            if (log.getNewValue() != null && !log.getNewValue().isEmpty()) {
                VBox newBox = new VBox(3);
                Label newLabel = new Label("Sonrası:");
                newLabel.getStyleClass().add("timeline-meta");
                Label newValueLabel = new Label(log.getNewValue());
                newValueLabel.setWrapText(true);
                newValueLabel.getStyleClass().add("timeline-after");
                newBox.getChildren().addAll(newLabel, newValueLabel);
                values.getChildren().add(newBox);
            }

            if (!values.getChildren().isEmpty()) {
                entry.getChildren().add(values);
            }
        }

        return entry;
    }

    private String formatTimestamp(java.time.LocalDateTime timestamp) {
        if (timestamp == null)
            return "";
        java.time.format.DateTimeFormatter formatter =
                java.time.format.DateTimeFormatter.ofPattern(
                        "dd MMM yyyy HH:mm", new java.util.Locale("tr"));
        return timestamp.format(formatter);
    }

    private String translateAction(String action) {
        if (action == null)
            return "";
        switch (action) {
            case "CREATE":
                return "Oluşturuldu";
            case "UPDATE":
                return "Güncellendi";
            case "DELETE":
                return "Silindi";
            case "ASSIGN":
                return "Atandı";
            case "COMPLETE":
                return "Tamamlandı";
            case "CANCEL":
                return "İptal Edildi";
            case "REOPEN":
                return "Fiş Yeniden Açıldı";
            case "RESCHEDULE":
                return "Yeniden Planlandı";
            case "RESUME":
                return "İşe Devam Edildi";
            case "ADD_PART":
                return "Parça Eklendi";
            default:
                return action;
        }
    }

    private void updateUI() {
        if (currentTicket == null)
            return;

        // Translate and display status
        boolean reopened = currentTicket.getReopenedAt() != null
                && !"COMPLETED".equals(currentTicket.getStatus())
                && !"CANCELLED".equals(currentTicket.getStatus());
        ticketTitle.setText(resourceBundle.getString("ticket.details.window_title")
                + (currentTicket.getId() != null ? " #" + currentTicket.getId() : ""));
        TableUiHelper.applyStatusBadge(lblStatus, currentTicket.getStatus(), resourceBundle);
        if (reopened) lblStatus.setText("Yeniden açıldı · " + lblStatus.getText());
        renderQuoteLines();
        txtDescription.setText(currentTicket.getDescription());
        txtNotes.setText(currentTicket.getNotes());
        boolean hasPrivateNote = currentTicket.getTechnicianPrivateNote() != null
                && !currentTicket.getTechnicianPrivateNote().isBlank();
        boolean showPrivateNote = hasPrivateNote || com.pusula.desktop.util.SessionManager.isAdmin();
        technicianPrivateNoteBox.setVisible(showPrivateNote);
        technicianPrivateNoteBox.setManaged(showPrivateNote);
        txtTechnicianPrivateNote.setText(
                hasPrivateNote ? currentTicket.getTechnicianPrivateNote() : "");
        boolean hasProgressReason = currentTicket.getWorkProgressReason() != null
                && !currentTicket.getWorkProgressReason().isBlank();
        workProgressBox.setVisible(hasProgressReason);
        workProgressBox.setManaged(hasProgressReason);
        if (hasProgressReason) {
            lblWorkProgressReason.setText(
                    "İşlemde · " + progressReasonLabel(currentTicket.getWorkProgressReason()));
            lblWorkProgressNote.setText(
                    currentTicket.getWorkProgressNote() == null
                            ? ""
                            : currentTicket.getWorkProgressNote());
        }
        if (currentTicket.getScheduledDate() != null) {
            assignmentDatePicker.setValue(currentTicket.getScheduledDate().toLocalDate());
            assignmentStartTime.setValue(currentTicket.getScheduledDate().toLocalTime()
                    .format(DateTimeFormatter.ofPattern("HH:mm")));
            LocalDateTime scheduledEnd = currentTicket.getScheduledEndDate();
            assignmentEndTime.setValue((scheduledEnd != null ? scheduledEnd.toLocalTime()
                    : currentTicket.getScheduledDate().toLocalTime().plusHours(2))
                    .format(DateTimeFormatter.ofPattern("HH:mm")));
        }
        // Check if ticket is completed
        boolean isCompleted = "COMPLETED".equals(currentTicket.getStatus());
        boolean isCancelled = "CANCELLED".equals(currentTicket.getStatus());
        boolean isClosed = isCompleted || isCancelled;
        financialSummary.setVisible(isCompleted);
        financialSummary.setManaged(isCompleted);
        if (isCompleted) {
            lblPartsTotal.setText(formatMoney(currentTicket.getPartsTotal()));
            lblLaborFee.setText(formatMoney(currentTicket.getLaborFee()));
            lblDiscountAmount.setText("−" + formatMoney(currentTicket.getDiscountAmount()));
            discountSummaryBox.setVisible(currentTicket.getDiscountAmount() != null && currentTicket.getDiscountAmount().signum() > 0);
            discountSummaryBox.setManaged(discountSummaryBox.isVisible());
            lblInvoiceTotal.setText(formatMoney(currentTicket.getInvoiceTotal()));
            lblCollectedAmount.setText(formatMoney(currentTicket.getCollectedAmount()));
            BigDecimal institutionAmount = currentTicket.getBillingPartyAmount() != null
                    ? currentTicket.getBillingPartyAmount() : BigDecimal.ZERO;
            BigDecimal totalOutstanding = currentTicket.getOutstandingAmount() != null
                    ? currentTicket.getOutstandingAmount() : BigDecimal.ZERO;
            lblOutstandingAmount.setText(formatMoney(totalOutstanding.subtract(institutionAmount).max(BigDecimal.ZERO)));
            lblBillingPartyAmount.setText(formatMoney(institutionAmount));
            lblBillingPartyAmountTitle.setText(currentTicket.getBillingPartyName() != null
                    ? currentTicket.getBillingPartyName() + " Carisine Aktarılan"
                    : resourceBundle.getString("ticket.financial.organization"));
            lblPaymentMethod.setText(paymentMethodLabel(currentTicket.getPaymentMethod()));
            LocalDateTime completedAt = currentTicket.getCompletedAt();
            lblCompletionDate.setText(completedAt != null
                    ? completedAt.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) : "-");
        }
        // Show recall button only for COMPLETED tickets
        btnCreateRecall.setVisible(isCompleted);
        btnCreateRecall.setManaged(isCompleted);
        // Show edit completed button only for COMPLETED tickets
        btnEditCompleted.setVisible(isCompleted && com.pusula.desktop.util.SessionManager.isAdmin());
        btnEditCompleted.setManaged(isCompleted && com.pusula.desktop.util.SessionManager.isAdmin());
        // Disable action buttons for closed tickets
        boolean canPlan=!isClosed && (com.pusula.desktop.util.SessionManager.isAdmin() || currentUserId!=null && currentUserId.equals(currentTicket.getAssignedTechnicianId()));
        btnMaintenance.setManaged(canPlan);btnMaintenance.setVisible(canPlan);
        lblJobType.setText(java.util.Arrays.stream(MaintenanceDialog.Job.values()).filter(j->j.name().equals(currentTicket.getJobType())).map(j->"İş türü: "+j).findFirst().orElse(""));
        btnCompleteService.setVisible(!isClosed);
        btnCompleteService.setManaged(!isClosed);
        btnCancelService.setVisible(!isClosed && !reopened);
        btnCancelService.setManaged(!isClosed && !reopened);
        btnAddPart.setDisable(isClosed);
        btnAddExpense.setDisable(isClosed);
        partsTable.refresh();
        expensesTable.refresh();

        // Disable editing for closed tickets
        txtNotes.setEditable(!isClosed);
        txtTechnicianPrivateNote.setEditable(com.pusula.desktop.util.SessionManager.isAdmin() && !isClosed);
        comboTechnician.setDisable(isClosed);
        assignmentDatePicker.setDisable(isClosed);
        assignmentStartTime.setDisable(isClosed);
        assignmentEndTime.setDisable(isClosed);

        // Disable assignment controls for Technicians
        if (com.pusula.desktop.util.SessionManager.isTechnician()) {
            comboTechnician.setDisable(true);
            assignmentDatePicker.setDisable(true);
            assignmentStartTime.setDisable(true);
            assignmentEndTime.setDisable(true);
        }

        // Status Change Button Logic
        boolean canChangeStatus = false;
        if (com.pusula.desktop.util.SessionManager.isAdmin() && !isClosed) {
            canChangeStatus = true;
        } else if (com.pusula.desktop.util.SessionManager.isTechnician()) {
            // Check if assigned to current user
            if (currentUserId != null && currentTicket.getAssignedTechnicianId() != null
                    && currentUserId.equals(currentTicket.getAssignedTechnicianId())) {
                canChangeStatus = "ASSIGNED".equals(currentTicket.getStatus());
            }
        }
        btnChangeStatus.setVisible(canChangeStatus);
        btnChangeStatus.setManaged(canChangeStatus);

        // Show parent link if this is a follow-up ticket
        if (currentTicket.getParentTicketId() != null) {
            lblParentLink.setText(
                    "Bu servis #" + currentTicket.getParentTicketId() + " nolu fişin devamıdır");
            lblParentLink.setVisible(true);
            lblParentLink.setManaged(true);
            lblParentLink.setOnMouseClicked(e -> openParentTicket(currentTicket.getParentTicketId()));
        } else {
            lblParentLink.setVisible(false);
            lblParentLink.setManaged(false);
        }
    }

    private String paymentMethodLabel(String method) {
        if (method == null) return "-";
        return switch (method) {
            case "CASH" -> "Nakit";
            case "CREDIT_CARD" -> "Kart";
            case "CURRENT_ACCOUNT" -> "Cari";
            case "WARRANTY" -> "Garantili ürün";
            default -> method;
        };
    }

    @FXML
    private void handleChangeStatus() {
        if (currentTicket == null)
            return;

        // Create a map for display text -> backend status
        java.util.Map<String, String> statusMap = new java.util.LinkedHashMap<>();
        if (com.pusula.desktop.util.SessionManager.isTechnician()) {
            statusMap.put(getStatusTranslation("IN_PROGRESS"), "IN_PROGRESS");
        } else {
            statusMap.put(getStatusTranslation("PENDING"), "PENDING");
            statusMap.put(getStatusTranslation("IN_PROGRESS"), "IN_PROGRESS");
            statusMap.put(getStatusTranslation("ASSIGNED"), "ASSIGNED");
        }

        List<String> choices = new java.util.ArrayList<>(statusMap.keySet());
        String currentStatusDisplay = getStatusTranslation(currentTicket.getStatus());

        ChoiceDialog<String> dialog = new ChoiceDialog<>(currentStatusDisplay, choices);
        com.pusula.desktop.util.ThemeHelper.applyToDialog(dialog, lblStatus.getScene().getWindow(),
                com.pusula.desktop.util.ThemeHelper.DialogProfile.COMPACT);
        dialog.setTitle(resourceBundle.getString("ticket.status.dialog.title"));
        dialog.setHeaderText(resourceBundle.getString("ticket.status.dialog.header"));
        dialog.setContentText(resourceBundle.getString("ticket.status.dialog.content"));

        dialog.showAndWait()
                .ifPresent(
                        newStatusDisplay -> {
                            String newStatusCode = statusMap.get(newStatusDisplay);
                            if (newStatusCode != null
                                    && !newStatusCode.equals(currentTicket.getStatus())) {
                                currentTicket.setStatus(newStatusCode);
                                ServiceTicketApi api =
                                        RetrofitClient.getClient().create(ServiceTicketApi.class);
                                api.updateTicket(currentTicket.getId(), currentTicket)
                                        .enqueue(
                                                new Callback<ServiceTicketDTO>() {
                                                    @Override
                                                    public void onResponse(
                                                            Call<ServiceTicketDTO> call,
                                                            Response<ServiceTicketDTO> response) {
                                                        if (response.isSuccessful()) {
                                                            Platform.runLater(
                                                                    () -> {
                                                                        currentTicket =
                                                                                response.body();
                                                                        updateUI();
                                                                        AlertHelper.showAlert(
                                                                                Alert.AlertType
                                                                                        .INFORMATION,
                                                                                lblStatus
                                                                                        .getScene()
                                                                                        .getWindow(),
                                                                                resourceBundle
                                                                                        .getString(
                                                                                                "dialog.title.success"),
                                                                                resourceBundle
                                                                                        .getString(
                                                                                                "msg.update.success"));
                                                                    });
                                                        } else {
                                                            // Handle permission errors (403, 500)
                                                            // by showing error and closing window
                                                            Platform.runLater(
                                                                    () -> {
                                                                        String errorMsg =
                                                                                "Durum"
                                                                                    + " güncellenemedi.";
                                                                        if (response.code() == 403
                                                                                || response.code()
                                                                                        == 500) {
                                                                            errorMsg =
                                                                                    "Bu servisi"
                                                                                        + " güncelleme"
                                                                                        + " yetkiniz"
                                                                                        + " bulunmamaktadır."
                                                                                        + " Sadece"
                                                                                        + " size"
                                                                                        + " atanmış"
                                                                                        + " servisleri"
                                                                                        + " güncelleyebilirsiniz.";
                                                                        }
                                                                        AlertHelper.showAlert(
                                                                                Alert.AlertType
                                                                                        .ERROR,
                                                                                lblStatus
                                                                                        .getScene()
                                                                                        .getWindow(),
                                                                                resourceBundle
                                                                                        .getString(
                                                                                                "dialog.title.error"),
                                                                                errorMsg);
                                                                        // Close the ticket details
                                                                        // window and return to
                                                                        // service list
                                                                        lblStatus
                                                                                .getScene()
                                                                                .getWindow()
                                                                                .hide();
                                                                    });
                                                        }
                                                    }

                                                    @Override
                                                    public void onFailure(
                                                            Call<ServiceTicketDTO> call,
                                                            Throwable t) {
                                                        Platform.runLater(
                                                                () -> {
                                                                    AlertHelper.showAlert(
                                                                            Alert.AlertType.ERROR,
                                                                            lblStatus
                                                                                    .getScene()
                                                                                    .getWindow(),
                                                                            resourceBundle
                                                                                    .getString(
                                                                                            "dialog.title.error"),
                                                                            "Bağlantı hatası: "
                                                                                    + t
                                                                                            .getMessage());
                                                                    lblStatus
                                                                            .getScene()
                                                                            .getWindow()
                                                                            .hide();
                                                                });
                                                    }
                                                });
                            }
                        });
    }

    private String getStatusTranslation(String status) {
        if (status == null)
            return "";
        switch (status) {
            case "PENDING":
                return resourceBundle.getString("status.pending");
            case "IN_PROGRESS":
                return resourceBundle.getString("status.in_progress");
            case "COMPLETED":
                return resourceBundle.getString("status.completed");
            case "CANCELLED":
                return resourceBundle.getString("status.cancelled");
            case "ASSIGNED":
                return resourceBundle.getString("status.assigned");
            default:
                return status;
        }
    }

    private void loadTechnicians() {
        UserApi api = RetrofitClient.getClient().create(UserApi.class);
        api.getTechnicians().enqueue(new Callback<List<UserDTO>>() {
            @Override
            public void onResponse(Call<List<UserDTO>> call, Response<List<UserDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> {
                        ObservableList<UserDTO> techs = FXCollections.observableArrayList(response.body());
                        comboTechnician.setItems(techs);

                        // Try to find current user ID from this list if not already set (e.g. for
                        // Technicians)
                        String currentUsername = com.pusula.desktop.util.SessionManager.getUsername();
                        if (currentUserId == null && currentUsername != null) {
                            for (UserDTO u : techs) {
                                if (u.getUsername().equals(currentUsername)) {
                                    currentUserId = u.getId();
                                    updateUI(); // Refresh UI to enable buttons
                                    break;
                                }
                            }
                        }

                        if (currentTicket != null && currentTicket.getAssignedTechnicianId() != null) {
                            for (UserDTO u : techs) {
                                if (u.getId().equals(currentTicket.getAssignedTechnicianId())) {
                                    comboTechnician.setValue(u);
                                    break;
                                }
                            }
                        }
                    });
                }
            }

            @Override
            public void onFailure(Call<List<UserDTO>> call, Throwable t) {
                Platform.runLater(() -> AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                        "Hata", "Teknisyenler yüklenemedi."));
            }
        });
    }

    private void loadUsedParts() {
        if (currentTicket == null)
            return;
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.getUsedParts(currentTicket.getId()).enqueue(new Callback<List<ServiceUsedPartDTO>>() {
            @Override
            public void onResponse(Call<List<ServiceUsedPartDTO>> call, Response<List<ServiceUsedPartDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> {
                        usedPartsList.clear();
                        usedPartsList.addAll(response.body());
                    });
                }
            }

            @Override
            public void onFailure(Call<List<ServiceUsedPartDTO>> call, Throwable t) {
                System.err.println("getUsedParts failed: " + t.getMessage());
                Platform.runLater(() -> AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                        "Hata", "Yedek parçalar yüklenemedi."));
            }
        });
    }

    private boolean canModifyParts() {
        return currentTicket != null
                && !"COMPLETED".equals(currentTicket.getStatus())
                && !"CANCELLED".equals(currentTicket.getStatus());
    }

    private String progressReasonLabel(String reason) {
        return switch (reason) {
            case "PART_PENDING" -> "Parça Bekleniyor";
            case "CUSTOMER_AVAILABILITY" -> "Müşteri Uygunluğu Bekleniyor";
            case "CUSTOMER_APPROVAL" -> "Müşteri Onayı Bekleniyor";
            case "EXTERNAL_SUPPORT" -> "Harici Destek Bekleniyor";
            case "RESCHEDULED" -> "Yeniden Planlandı";
            default -> "Diğer";
        };
    }

    private boolean canModifyExpenses() {
        return canModifyParts();
    }

    private void changePartQuantity(ServiceUsedPartDTO part, int change) {
        if (part == null || !canModifyParts() || part.getQuantityUsed() == null) {
            return;
        }
        BigDecimal newQuantity = part.getQuantityUsed().add(quantityStep(part).multiply(BigDecimal.valueOf(change)));
        if (newQuantity.signum() > 0) {
            updatePartQuantity(part, newQuantity);
        }
    }

    private void editPartQuantity(ServiceUsedPartDTO part) {
        if (part == null || !canModifyParts()) {
            return;
        }
        TextInputDialog dialog = new TextInputDialog(formatQuantity(part.getQuantityUsed()));
        com.pusula.desktop.util.ThemeHelper.applyToDialog(dialog, lblStatus.getScene().getWindow(),
                com.pusula.desktop.util.ThemeHelper.DialogProfile.FORM);
        dialog.setTitle("Kullanılan Miktarı Düzenle");
        dialog.setHeaderText(part.getPartName());
        dialog.setContentText("Miktar (" + unitShort(part.getUnitOfMeasure()) + "):");
        dialog.showAndWait().ifPresent(value -> {
            try {
                BigDecimal quantity = new BigDecimal(value.trim().replace(',', '.'));
                if (quantity.signum() > 0) updatePartQuantity(part, quantity);
            } catch (NumberFormatException ignored) {
                AlertHelper.showAlert(Alert.AlertType.WARNING, lblStatus.getScene().getWindow(),
                        "Geçersiz Miktar", "Lütfen geçerli bir miktar girin.");
            }
        });
    }

    private void updatePartQuantity(ServiceUsedPartDTO part, BigDecimal quantity) {
        ServiceUsedPartDTO request = ServiceUsedPartDTO.builder()
                .quantityUsed(quantity)
                .build();
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.updateUsedPart(currentTicket.getId(), part.getId(), request)
                .enqueue(new Callback<ServiceUsedPartDTO>() {
                    @Override
                    public void onResponse(Call<ServiceUsedPartDTO> call, Response<ServiceUsedPartDTO> response) {
                        Platform.runLater(() -> {
                            if (response.isSuccessful()) {
                                loadUsedParts();
                            } else {
                                AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                                        "Hata", "Parça adedi güncellenemedi: " + response.code());
                            }
                        });
                    }

                    @Override
                    public void onFailure(Call<ServiceUsedPartDTO> call, Throwable t) {
                        Platform.runLater(() -> AlertHelper.showAlert(Alert.AlertType.ERROR,
                                lblStatus.getScene().getWindow(), "Hata", t.getMessage()));
                    }
                });
    }

    private void deleteUsedPart(ServiceUsedPartDTO part) {
        if (part == null || !canModifyParts()) {
            return;
        }
        if (AlertHelper.showConfirmation(lblStatus.getScene().getWindow(), "Kullanılan Parçayı Sil",
                part.getPartName() + " parçası fişten silinsin ve " + part.getQuantityUsed()
                        + " adet stoğa iade edilsin mi?")) {
            ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
            api.deleteUsedPart(currentTicket.getId(), part.getId()).enqueue(new Callback<Void>() {
                @Override
                public void onResponse(Call<Void> call, Response<Void> response) {
                    Platform.runLater(() -> {
                        if (response.isSuccessful()) {
                            loadUsedParts();
                        } else {
                            AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                                    "Hata", "Parça silinemedi: " + response.code());
                        }
                    });
                }

                @Override
                public void onFailure(Call<Void> call, Throwable t) {
                    Platform.runLater(() -> AlertHelper.showAlert(Alert.AlertType.ERROR,
                            lblStatus.getScene().getWindow(), "Hata", t.getMessage()));
                }
            });
        }
    }

    private void loadCustomerInfo() {
        if (currentTicket == null) return;
        Long customerId = currentTicket.getCustomerId();
        String listedName = currentTicket.getCustomerName();
        lblCustomerName.setText(listedName == null || listedName.isBlank() ? "—" : listedName);
        lblCustomerPhone.setText("—");
        lblCustomerAddress.setText("—");
        btnWhatsApp.setDisable(true);
        if (customerId == null) return;

        CustomerApi customerApi = RetrofitClient.getClient().create(CustomerApi.class);
        customerApi.getCustomerById(customerId).enqueue(new Callback<CustomerDTO>() {
            @Override
            public void onResponse(Call<CustomerDTO> call, Response<CustomerDTO> response) {
                if (!response.isSuccessful() || response.body() == null) return;
                CustomerDTO customer = response.body();
                Platform.runLater(() -> {
                    if (currentTicket == null || !customerId.equals(currentTicket.getCustomerId())) return;
                    if (customer.getName() != null && !customer.getName().isBlank()) lblCustomerName.setText(customer.getName());
                    if (customer.getAddress() != null && !customer.getAddress().isBlank()) lblCustomerAddress.setText(customer.getAddress());
                    if (customer.getPhone() != null && !customer.getPhone().isBlank()) {
                        lblCustomerPhone.setText(customer.getPhone());
                        btnWhatsApp.setDisable(false);
                    }
                });
            }

            @Override
            public void onFailure(Call<CustomerDTO> call, Throwable failure) {
                // The name from the service ticket remains available offline.
            }
        });
    }

    @FXML
    private void handleWhatsAppClick() {
        if (lblCustomerPhone.getText() != null
                && !lblCustomerPhone.getText().trim().isEmpty()
                && !lblCustomerPhone.getText().equals("-")) {
            WhatsAppHelper.openWhatsApp(lblCustomerPhone.getText());
        } else {
            AlertHelper.showAlert(Alert.AlertType.WARNING, lblStatus.getScene().getWindow(),
                    "Uyarı", "Geçerli bir telefon numarası bulunamadı.");
        }
    }

    // ===== External Expenses Methods =====

    private void loadExpenses() {
        if (currentTicket == null)
            return;

        ServiceTicketExpenseApi api = RetrofitClient.getClient().create(ServiceTicketExpenseApi.class);
        api.getExpenses(currentTicket.getId()).enqueue(new Callback<List<ServiceTicketExpenseDTO>>() {
            @Override
            public void onResponse(Call<List<ServiceTicketExpenseDTO>> call,
                    Response<List<ServiceTicketExpenseDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> {
                        expensesList.clear();
                        expensesList.addAll(response.body());
                    });
                }
            }

            @Override
            public void onFailure(Call<List<ServiceTicketExpenseDTO>> call, Throwable t) {
                // Silently fail - expenses are optional
            }
        });
    }

    @FXML
    private void handleAddExpense() {
        if (!canModifyExpenses()) return;
        showExpenseDialog(null);
    }

    private void showExpenseDialog(ServiceTicketExpenseDTO existingExpense) {
        if (currentTicket == null || !canModifyExpenses())
            return;

        Dialog<ServiceTicketExpenseDTO> dialog = new Dialog<>();
        com.pusula.desktop.util.ThemeHelper.applyToDialog(dialog, lblStatus.getScene().getWindow(),
                com.pusula.desktop.util.ThemeHelper.DialogProfile.FORM);
        boolean editing = existingExpense != null;
        dialog.setTitle(resourceBundle.getString(editing
                ? "ticket.expense.edit.title" : "ticket.expense.add.title"));
        dialog.setHeaderText(resourceBundle.getString(editing
                ? "ticket.expense.edit.header" : "ticket.expense.add.header"));

        // Form fields
        TextField descField = new TextField();
        descField.setPromptText(resourceBundle.getString("ticket.expense.description_prompt"));
        TextField supplierField = new TextField();
        supplierField.setPromptText(resourceBundle.getString("ticket.expense.supplier_prompt"));
        com.pusula.desktop.util.CurrencyTextField amountField = new com.pusula.desktop.util.CurrencyTextField();
        amountField.setPromptText(resourceBundle.getString("ticket.expense.amount_prompt"));
        TextArea notesField = new TextArea();
        notesField.setPromptText(resourceBundle.getString("ticket.expense.notes_prompt"));
        notesField.setPrefRowCount(2);
        if (editing) {
            descField.setText(existingExpense.getDescription());
            supplierField.setText(existingExpense.getSupplier());
            amountField.setRawValue(existingExpense.getAmount());
            notesField.setText(existingExpense.getNotes());
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.add(new Label(resourceBundle.getString("ticket.expense.description")), 0, 0);
        grid.add(descField, 1, 0);
        grid.add(new Label(resourceBundle.getString("ticket.expense.supplier")), 0, 1);
        grid.add(supplierField, 1, 1);
        grid.add(new Label(resourceBundle.getString("ticket.expense.amount")), 0, 2);
        grid.add(amountField, 1, 2);
        grid.add(new Label(resourceBundle.getString("ticket.expense.notes")), 0, 3);
        grid.add(notesField, 1, 3);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getStyleClass().add("expense-form-dialog");
        dialog.getDialogPane().setMinWidth(620);
        dialog.getDialogPane().setPrefWidth(620);
        javafx.scene.layout.ColumnConstraints labelColumn = new javafx.scene.layout.ColumnConstraints(112);
        javafx.scene.layout.ColumnConstraints fieldColumn = new javafx.scene.layout.ColumnConstraints();
        fieldColumn.setMinWidth(380);
        fieldColumn.setHgrow(javafx.scene.layout.Priority.ALWAYS);
        grid.getColumnConstraints().setAll(labelColumn, fieldColumn);
        for (javafx.scene.Node node : grid.getChildren()) {
            if (node instanceof Label label) {
                label.setWrapText(false);
                label.setMinWidth(112);
            }
            Integer column = GridPane.getColumnIndex(node);
            if (column != null && column == 1) {
                GridPane.setHgrow(node, javafx.scene.layout.Priority.ALWAYS);
                if (node instanceof javafx.scene.control.Control control) control.setMaxWidth(Double.MAX_VALUE);
            }
        }
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.setResultConverter(button -> {
            if (button == ButtonType.OK) {
                try {
                    BigDecimal amount = amountField.getRawValue();
                    return ServiceTicketExpenseDTO.builder()
                            .id(editing ? existingExpense.getId() : null)
                            .serviceTicketId(currentTicket.getId())
                            .description(descField.getText())
                            .supplier(supplierField.getText().isEmpty() ? null : supplierField.getText())
                            .amount(amount)
                            .notes(notesField.getText().isEmpty() ? null : notesField.getText())
                            .build();
                } catch (NumberFormatException e) {
                    AlertHelper.showAlert(Alert.AlertType.ERROR, dialog.getDialogPane().getScene().getWindow(),
                            "Hata", "Geçersiz tutar formatı");
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(expense -> {
            if (expense != null && expense.getDescription() != null && !expense.getDescription().isEmpty()) {
                if (editing) {
                    updateExpense(expense);
                } else {
                    saveExpense(expense);
                }
            }
        });
    }

    private void updateExpense(ServiceTicketExpenseDTO expense) {
        ServiceTicketExpenseApi api = RetrofitClient.getClient().create(ServiceTicketExpenseApi.class);
        api.updateExpense(currentTicket.getId(), expense.getId(), expense)
                .enqueue(
                        new Callback<ServiceTicketExpenseDTO>() {
                            @Override
                            public void onResponse(
                                    Call<ServiceTicketExpenseDTO> call,
                                    Response<ServiceTicketExpenseDTO> response) {
                                Platform.runLater(
                                        () -> {
                                            if (response.isSuccessful()) {
                                                loadExpenses();
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.INFORMATION,
                                                        lblStatus.getScene().getWindow(),
                                                        "Başarılı",
                                                        "Dış gider güncellendi");
                                            } else {
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        lblStatus.getScene().getWindow(),
                                                        "Hata",
                                                        "Gider güncellenemedi: " + response.code());
                                            }
                                        });
                            }

                            @Override
                            public void onFailure(Call<ServiceTicketExpenseDTO> call, Throwable t) {
                                Platform.runLater(
                                        () ->
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        lblStatus.getScene().getWindow(),
                                                        "Hata",
                                                        "Bağlantı hatası: " + t.getMessage()));
                            }
                        });
    }

    private void saveExpense(ServiceTicketExpenseDTO expense) {
        ServiceTicketExpenseApi api = RetrofitClient.getClient().create(ServiceTicketExpenseApi.class);
        api.addExpense(currentTicket.getId(), expense)
                .enqueue(
                        new Callback<ServiceTicketExpenseDTO>() {
                            @Override
                            public void onResponse(
                                    Call<ServiceTicketExpenseDTO> call,
                                    Response<ServiceTicketExpenseDTO> response) {
                                if (response.isSuccessful()) {
                                    Platform.runLater(
                                            () -> {
                                                loadExpenses();
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.INFORMATION,
                                                        lblStatus.getScene().getWindow(),
                                                        "Başarılı",
                                                        "Dış gider eklendi");
                                            });
                                } else {
                                    Platform.runLater(
                                            () ->
                                                    AlertHelper.showAlert(
                                                            Alert.AlertType.ERROR,
                                                            lblStatus.getScene().getWindow(),
                                                            "Hata",
                                                            "Gider eklenemedi: "
                                                                    + response.code()));
                                }
                            }

                            @Override
                            public void onFailure(Call<ServiceTicketExpenseDTO> call, Throwable t) {
                                Platform.runLater(
                                        () ->
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        lblStatus.getScene().getWindow(),
                                                        "Hata",
                                                        "Bağlantı hatası: " + t.getMessage()));
                            }
                        });
    }

    private void deleteExpense(ServiceTicketExpenseDTO expense) {
        if (AlertHelper.showConfirmation(lblStatus.getScene().getWindow(), "Dış Gideri Sil",
                "Bu dış gideri silmek istediğinizden emin misiniz?")) {
                ServiceTicketExpenseApi api = RetrofitClient.getClient().create(ServiceTicketExpenseApi.class);
            api.deleteExpense(currentTicket.getId(), expense.getId())
                    .enqueue(
                            new Callback<Void>() {
                                @Override
                                public void onResponse(Call<Void> call, Response<Void> response) {
                                    if (response.isSuccessful()) {
                                        Platform.runLater(() -> loadExpenses());
                                    } else {
                                        Platform.runLater(
                                                () ->
                                                        AlertHelper.showAlert(
                                                                Alert.AlertType.ERROR,
                                                                lblStatus.getScene().getWindow(),
                                                                "Hata",
                                                                "Silinemedi: " + response.code()));
                                    }
                                }

                                @Override
                                public void onFailure(Call<Void> call, Throwable t) {
                                    Platform.runLater(
                                            () ->
                                                    AlertHelper.showAlert(
                                                            Alert.AlertType.ERROR,
                                                            lblStatus.getScene().getWindow(),
                                                            "Hata",
                                                            t.getMessage()));
                                }
                            });
        }
    }

    @FXML
    private void handleSaveNotes() {
        if (currentTicket == null)
            return;
        setButtonBusy(btnSaveNotes, true, "Kaydediliyor…", "Notları Kaydet");
        currentTicket.setNotes(txtNotes.getText());
        if (com.pusula.desktop.util.SessionManager.isAdmin()) {
            currentTicket.setTechnicianPrivateNote(txtTechnicianPrivateNote.getText());
        }

        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.updateTicket(currentTicket.getId(), currentTicket).enqueue(new Callback<ServiceTicketDTO>() {
            @Override
            public void onResponse(Call<ServiceTicketDTO> call, Response<ServiceTicketDTO> response) {
                Platform.runLater(() -> {
                    setButtonBusy(btnSaveNotes, false, "Kaydediliyor…", "Notları Kaydet");
                    if (response.isSuccessful()) {
                        AlertHelper.showSuccess(lblStatus.getScene().getWindow(), "Kaydedildi",
                                "Teknisyen notları güncellendi.");
                    } else {
                        AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                                "Notlar Kaydedilemedi", "Sunucu yanıtı: " + response.code());
                    }
                });
            }

            @Override
            public void onFailure(Call<ServiceTicketDTO> call, Throwable t) {
                Platform.runLater(() -> {
                    setButtonBusy(btnSaveNotes, false, "Kaydediliyor…", "Notları Kaydet");
                    AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                            "Notlar Kaydedilemedi", t.getMessage());
                });
            }
        });
    }

    @FXML
    private void handleAssign() {
        UserDTO selectedTech = comboTechnician.getValue();
        if (selectedTech == null || currentTicket == null)
            return;

        if (assignmentDatePicker.getValue() == null
                || assignmentStartTime.getValue() == null || assignmentEndTime.getValue() == null) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, lblStatus.getScene().getWindow(),
                    "Eksik Planlama", "Atama tarihi, başlangıç ve bitiş saatini seçin.");
            return;
        }
        LocalTime startTime = LocalTime.parse(assignmentStartTime.getValue());
        LocalTime endTime = LocalTime.parse(assignmentEndTime.getValue());
        if (!endTime.isAfter(startTime)) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, lblStatus.getScene().getWindow(),
                    "Geçersiz Saat Aralığı", "Bitiş saati başlangıç saatinden sonra olmalıdır.");
            return;
        }
        LocalDateTime scheduledStart = LocalDateTime.of(assignmentDatePicker.getValue(), startTime);
        LocalDateTime scheduledEnd = LocalDateTime.of(assignmentDatePicker.getValue(), endTime);

        setButtonBusy(btnAssign, true, "Atanıyor…", resourceBundle.getString("ticket.assign.technician"));

        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.assignTechnicianWithSchedule(currentTicket.getId(), selectedTech.getId(),
                scheduledStart.toString(), scheduledEnd.toString()).enqueue(new Callback<ServiceTicketDTO>() {
            @Override
            public void onResponse(Call<ServiceTicketDTO> call, Response<ServiceTicketDTO> response) {
                Platform.runLater(() -> {
                    setButtonBusy(btnAssign, false, "Atanıyor…", resourceBundle.getString("ticket.assign.technician"));
                    if (response.isSuccessful()) {
                        currentTicket = response.body();
                        updateUI();
                        AlertHelper.showSuccess(lblStatus.getScene().getWindow(),
                                resourceBundle.getString("dialog.assign.title"),
                                resourceBundle.getString("dialog.assign.message"));
                    } else {
                        AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                                "Atama Başarısız", "Sunucu yanıtı: " + response.code());
                    }
                });
            }

            @Override
            public void onFailure(Call<ServiceTicketDTO> call, Throwable t) {
                Platform.runLater(() -> {
                    setButtonBusy(btnAssign, false, "Atanıyor…", resourceBundle.getString("ticket.assign.technician"));
                    AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                            "Atama Başarısız", t.getMessage());
                });
            }
        });
    }

    private void setButtonBusy(Button button, boolean busy, String busyText, String idleText) {
        if (button == null) return;
        button.setDisable(busy);
        button.setText(busy ? busyText : idleText);
        if (busy && !button.getStyleClass().contains("button-busy"))
            button.getStyleClass().add("button-busy");
        if (!busy) button.getStyleClass().remove("button-busy");
    }

    @FXML
    private void handleAddPart() {
        try {
            // Load the part selection dialog
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/part_selection_dialog.fxml"), resourceBundle);
            javafx.scene.Parent root = loader.load();
            PartSelectionDialogController controller = loader.getController();

            // Create a new stage for the dialog
            javafx.stage.Stage dialogStage = new javafx.stage.Stage();
            dialogStage.setTitle(resourceBundle.getString("part.selection.title"));
            dialogStage.setScene(com.pusula.desktop.util.ThemeHelper.createDialogScene(root));
            com.pusula.desktop.util.ThemeHelper.configureDialogStage(dialogStage, lblStatus.getScene().getWindow(),
                    com.pusula.desktop.util.ThemeHelper.DialogProfile.WORKFLOW);
            dialogStage.initModality(javafx.stage.Modality.APPLICATION_MODAL);

            // Set callback for when part is selected
            controller.setOnPartSelected(() -> {
                InventoryDTO selectedPart = controller.getSelectedPart();
                BigDecimal quantity = controller.getSelectedQuantity();

                if (selectedPart != null && quantity != null) {
                    addPartToTicket(selectedPart.getId(), quantity);
                }
            });

            dialogStage.showAndWait();

        } catch (Exception e) {
            e.printStackTrace();
            AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                    resourceBundle.getString("dialog.title.error"),
                    "Yedek parça seçim ekranı açılamadı: " + e.getMessage());
        }
    }

    private void addPartToTicket(Long inventoryId, BigDecimal quantity) {
        ServiceUsedPartDTO dto = ServiceUsedPartDTO.builder()
                .inventoryId(inventoryId)
                .quantityUsed(quantity)
                .build();
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.addUsedPart(currentTicket.getId(), dto).enqueue(new Callback<ServiceUsedPartDTO>() {
            @Override
            public void onResponse(Call<ServiceUsedPartDTO> call, Response<ServiceUsedPartDTO> response) {
                if (response.isSuccessful()) {
                    Platform.runLater(() -> {
                        loadUsedParts();
                        AlertHelper.showAlert(Alert.AlertType.INFORMATION, lblStatus.getScene().getWindow(),
                                resourceBundle.getString("dialog.title.success"),
                                resourceBundle.getString("msg.save.success"));
                    });
                } else {
                    Platform.runLater(
                            () -> AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                                    resourceBundle.getString("dialog.title.error"),
                                    "Yedek parça eklenemedi: " + response.code()));
                }
            }

            @Override
            public void onFailure(Call<ServiceUsedPartDTO> call, Throwable t) {
                Platform.runLater(() -> AlertHelper.showAlert(Alert.AlertType.ERROR,
                        lblStatus.getScene().getWindow(),
                        resourceBundle.getString("dialog.title.error"),
                        t.getMessage()));
            }
        });
    }

    @FXML
    private void handleEditCompleted() {
        if (currentTicket == null || !"COMPLETED".equals(currentTicket.getStatus()))
            return;
        NotificationService.promptSecret(lblStatus.getScene().getWindow(),
                        "Admin Doğrulama",
                        "Tamamlanan fişi yeniden açmak için kendi yönetici şifrenizi girin.")
                .ifPresent(this::reopenCompletedTicket);
    }

    private void reopenCompletedTicket(String password) {
        AuthRequest authRequest = new AuthRequest(
                com.pusula.desktop.util.SessionManager.getUsername(), password);
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.reopenCompletedService(currentTicket.getId(), authRequest)
                .enqueue(
                        new Callback<ServiceTicketDTO>() {
                            @Override
                            public void onResponse(
                                    Call<ServiceTicketDTO> call,
                                    Response<ServiceTicketDTO> response) {
                                Platform.runLater(
                                        () -> {
                                            if (response.isSuccessful()
                                                    && response.body() != null) {
                                                currentTicket = response.body();
                                                updateUI();
                                                loadUsedParts();
                                                loadExpenses();
                                                AlertHelper.showSuccess(
                                                        lblStatus.getScene().getWindow(),
                                                        "Fiş Yeniden Açıldı",
                                                        "Fiş artık normal bir açık servis gibi"
                                                            + " düzenlenebilir. Parça, dış gider,"
                                                            + " not ve teknisyen değişikliklerinden"
                                                            + " sonra yeniden kapatın.");
                                            } else {
                                                String message =
                                                        com.pusula.desktop.util.ApiErrorHelper
                                                                .message(
                                                                        response,
                                                                        "Fiş yeniden açılamadı."
                                                                            + " Şifrenizi ve cari"
                                                                            + " durumunu kontrol"
                                                                            + " edin.");
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        lblStatus.getScene().getWindow(),
                                                        "Fiş Yeniden Açılamadı",
                                                        message);
                                            }
                                        });
                            }

                            @Override
                            public void onFailure(Call<ServiceTicketDTO> call, Throwable t) {
                                Platform.runLater(
                                        () ->
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        lblStatus.getScene().getWindow(),
                                                        "Fiş Yeniden Açılamadı",
                                                        t.getMessage()));
                            }
                        });
    }

    private void openParentTicket(Long parentId) {
        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.getAllTickets().enqueue(new Callback<List<ServiceTicketDTO>>() {
            @Override
            public void onResponse(Call<List<ServiceTicketDTO>> call, Response<List<ServiceTicketDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    ServiceTicketDTO parent = response.body().stream()
                            .filter(t -> t.getId().equals(parentId))
                            .findFirst()
                            .orElse(null);
                    if (parent != null) {
                        Platform.runLater(() -> setTicket(parent));
                    }
                }
            }

            @Override
            public void onFailure(Call<List<ServiceTicketDTO>> call, Throwable t) {
                // Silently fail or log
            }
        });
    }

    @FXML
    private void handleCreateRecall() {
        if (currentTicket == null)
            return;

        ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
        api.createFollowUp(currentTicket.getId()).enqueue(new Callback<ServiceTicketDTO>() {
            @Override
            public void onResponse(Call<ServiceTicketDTO> call, Response<ServiceTicketDTO> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> {
                        AlertHelper.showAlert(Alert.AlertType.INFORMATION, lblStatus.getScene().getWindow(),
                                resourceBundle.getString("dialog.title.success"),
                                "Yeni servis fişi oluşturuldu: #" + response.body().getId());
                        // Refresh to show the new ticket created
                    });
                }
            }

            @Override
            public void onFailure(Call<ServiceTicketDTO> call, Throwable t) {
                Platform.runLater(() -> {
                    AlertHelper.showAlert(Alert.AlertType.ERROR, lblStatus.getScene().getWindow(),
                            resourceBundle.getString("dialog.title.error"),
                            "Yeni servis oluşturulamadı: " + t.getMessage());
                });
            }
        });
    }

    @FXML
    private void handleCancelService() {
        if (currentTicket == null)
            return;

        if (AlertHelper.showConfirmation(
                lblStatus.getScene().getWindow(),
                "Servisi İptal Et",
                "Bu servisi iptal etmek istediğinizden emin misiniz? Kullanılan parçalar stoğa iade"
                    + " edilecektir.")) {
                ServiceTicketApi api = RetrofitClient.getClient().create(ServiceTicketApi.class);
            api.cancelService(currentTicket.getId())
                    .enqueue(
                            new Callback<ServiceTicketDTO>() {
                                @Override
                                public void onResponse(
                                        Call<ServiceTicketDTO> call,
                                        Response<ServiceTicketDTO> response) {
                                    if (response.isSuccessful() && response.body() != null) {
                                        Platform.runLater(
                                                () -> {
                                                    currentTicket = response.body();
                                                    updateUI();
                                                    AlertHelper.showSuccess(
                                                            lblStatus.getScene().getWindow(),
                                                            "Servis İptal Edildi",
                                                            "Kullanılan parçalar stoğa iade"
                                                                + " edildi.");
                                                });
                                    } else {
                                        String message =
                                                com.pusula.desktop.util.ApiErrorHelper.message(
                                                        response, "Servis iptal edilemedi.");
                                        Platform.runLater(
                                                () ->
                                                        AlertHelper.showAlert(
                                                                Alert.AlertType.ERROR,
                                                                lblStatus.getScene().getWindow(),
                                                                "İptal Başarısız",
                                                                message));
                                    }
                                }

                                @Override
                                public void onFailure(Call<ServiceTicketDTO> call, Throwable t) {
                                    Platform.runLater(
                                            () ->
                                                    AlertHelper.showAlert(
                                                            Alert.AlertType.ERROR,
                                                            lblStatus.getScene().getWindow(),
                                                            "Hata",
                                                            t.getMessage()));
                                }
                            });
        }
    }

    private String formatMoney(BigDecimal amount) {
        BigDecimal safeAmount = amount != null ? amount : BigDecimal.ZERO;
        return String.format(Locale.of("tr", "TR"), "%,.2f ₺", safeAmount);
    }

    private static BigDecimal quantityStep(ServiceUsedPartDTO part) {
        return "ADET".equals(part.getUnitOfMeasure()) ? BigDecimal.ONE : new BigDecimal("0.001");
    }

    private static String formatQuantity(BigDecimal quantity) {
        return quantity == null
                ? "0"
                : quantity.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String unitShort(String unit) {
        return switch (unit == null ? "ADET" : unit) {
            case "KG" -> "kg";
            case "GRAM" -> "gr";
            case "METRE" -> "m";
            case "LITRE" -> "lt";
            default -> "adet";
        };
    }

    @FXML
    private void handleCompleteService() {
        if (currentTicket != null
                && currentTicket.getQuoteLines().stream().anyMatch(l -> l.used() == null)) {
            AlertHelper.showAlert(
                    Alert.AlertType.INFORMATION,
                    lblStatus.getScene().getWindow(),
                    "Fiş kalemleri",
                    "Önce teklif kalemlerinde kullanılan adetleri onaylayın.");
            return;
        }
        if (currentTicket == null) return;
        BigDecimal partsTotal = usedPartsList.stream().map(part -> {
            BigDecimal price = part.getSellingPriceSnapshot() == null ? BigDecimal.ZERO : part.getSellingPriceSnapshot();
            BigDecimal quantity = part.getQuantityUsed() == null ? BigDecimal.ZERO : part.getQuantityUsed();
            return price.multiply(quantity);
        }).reduce(BigDecimal.ZERO, BigDecimal::add);
        new com.pusula.desktop.util.ServiceCollectionDialog(
                        lblStatus.getScene().getWindow(),
                        currentTicket,
                        partsTotal.add(currentTicket.getQuotePartsTotal()),
                        completed -> {
                            currentTicket = completed;
                            updateUI();
                            AlertHelper.showAlert(
                                    Alert.AlertType.INFORMATION,
                                    lblStatus.getScene().getWindow(),
                                    resourceBundle.getString("dialog.title.success"),
                                    resourceBundle.getString("dialog.complete.success"));
                        })
                .show();
    }

    @FXML
    private void handlePrintPdf() {
        if (currentTicket == null)
            return;

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("PDF Kaydet");
        fileChooser.setInitialFileName("servis_raporu_" + currentTicket.getId() + ".pdf");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("PDF Dosyaları", "*.pdf"));

        File file = fileChooser.showSaveDialog(lblStatus.getScene().getWindow());
        if (file != null) {
            downloadServicePdf(currentTicket.getId(), file);
        }
    }

    private void downloadServicePdf(Long ticketId, File destination) {
        ReportApi reportApi = RetrofitClient.getClient().create(ReportApi.class);
        reportApi
                .downloadServiceReport(ticketId)
                .enqueue(
                        new Callback<ResponseBody>() {
                            @Override
                            public void onResponse(
                                    Call<ResponseBody> call, Response<ResponseBody> response) {
                                if (response.isSuccessful() && response.body() != null) {
                                    try {
                                        byte[] bytes = response.body().bytes();
                                        Files.write(destination.toPath(), bytes);

                                        Platform.runLater(
                                                () -> {
                                                    AlertHelper.showAlert(
                                                            Alert.AlertType.INFORMATION,
                                                            lblStatus.getScene().getWindow(),
                                                            resourceBundle.getString(
                                                                    "dialog.title.success"),
                                                            resourceBundle.getString(
                                                                    "report.save_success"));

                                                    // Optional: Auto-open PDF
                                                    try {
                                                        if (java.awt.Desktop.isDesktopSupported()) {
                                                            java.awt.Desktop.getDesktop()
                                                                    .open(destination);
                                                        }
                                                    } catch (Exception e) {
                                                        // Silently fail if can't open
                                                    }
                                                });
                                    } catch (Exception e) {
                                        Platform.runLater(
                                                () -> {
                                                    AlertHelper.showAlert(
                                                            Alert.AlertType.ERROR,
                                                            lblStatus.getScene().getWindow(),
                                                            resourceBundle.getString(
                                                                    "dialog.title.error"),
                                                            resourceBundle.getString(
                                                                            "report.save_error")
                                                                    + ": "
                                                                    + e.getMessage());
                                                });
                                    }
                                } else {
                                    Platform.runLater(
                                            () -> {
                                                AlertHelper.showAlert(
                                                        Alert.AlertType.ERROR,
                                                        lblStatus.getScene().getWindow(),
                                                        resourceBundle.getString(
                                                                "dialog.title.error"),
                                                        "PDF oluşturulamadı: " + response.code());
                                            });
                                }
                            }

                            @Override
                            public void onFailure(Call<ResponseBody> call, Throwable t) {
                                Platform.runLater(
                                        () -> {
                                            AlertHelper.showAlert(
                                                    Alert.AlertType.ERROR,
                                                    lblStatus.getScene().getWindow(),
                                                    resourceBundle.getString("dialog.title.error"),
                                                    t.getMessage());
                                        });
                            }
                        });
    }
}
