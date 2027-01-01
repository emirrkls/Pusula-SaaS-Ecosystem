package com.pusula.desktop.controller;

import com.pusula.desktop.api.CustomerApi;
import com.pusula.desktop.api.ServiceTicketApi;
import com.pusula.desktop.api.UserApi;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.dto.ServiceTicketDTO;
import com.pusula.desktop.dto.UserDTO;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.AlertHelper;
import com.pusula.desktop.util.CustomerSearchSupport;
import com.pusula.desktop.util.ThemeHelper;
import com.pusula.desktop.util.UTF8Control;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

public class TicketDialogController {
    @FXML private ComboBox<MaintenanceDialog.Job> jobTypeBox;

    @FXML
    private ComboBox<CustomerDTO> customerComboBox;

    @FXML
    private TextField descriptionField;

    @FXML
    private DatePicker datePicker;

    @FXML
    private ComboBox<String> startTimeComboBox;

    @FXML
    private ComboBox<String> endTimeComboBox;

    @FXML
    private ComboBox<UserDTO> technicianComboBox;

    @FXML
    private TextArea notesArea;

    @FXML
    private TextArea technicianPrivateNoteArea;

    @FXML private javafx.scene.layout.VBox equipmentRow;
    @FXML private ComboBox<CustomerDevice> equipmentBox;
    @FXML private javafx.scene.layout.HBox customerPicker;
    @FXML private Label customerIdentity;
    @FXML private Button saveTicketButton;
    private final CustomerDTO fixedCustomer;
    private final Retrofit client;
    private Runnable onSaveSuccess;

    public TicketDialogController() {
        this(null);
    }

    TicketDialogController(CustomerDTO customer) {
        this(customer, RetrofitClient.getClient());
    }

    TicketDialogController(CustomerDTO customer, Retrofit client) {
        this.fixedCustomer = customer;
        this.client = client;
    }

    static void showNew(Window owner, CustomerDTO customer, List<CustomerDevice> devices,
                        CustomerDevice selected, Runnable onSaved) throws java.io.IOException {
        var bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
        var loader = new FXMLLoader(TicketDialogController.class.getResource("/view/ticket_dialog.fxml"), bundle);
        var controller = new TicketDialogController(customer);
        loader.setControllerFactory(type -> controller);
        Parent root = loader.load();
        controller.setDevices(devices, selected);
        controller.setOnSaveSuccess(onSaved);
        Stage stage = new Stage();
        stage.setTitle("Yeni servis işi");
        stage.setScene(ThemeHelper.createDialogScene(root));
        ThemeHelper.configureDialogStage(stage, owner, ThemeHelper.DialogProfile.WORKFLOW);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.showAndWait();
    }

    private ObservableList<CustomerDTO> allCustomers;
    private ObservableList<CustomerDTO> filteredCustomers;
    private ResourceBundle bundle;

    public void setOnSaveSuccess(Runnable onSaveSuccess) {
        this.onSaveSuccess = onSaveSuccess;
    }

    @FXML
    public void initialize() {
        jobTypeBox.getItems().setAll(MaintenanceDialog.Job.values());jobTypeBox.setValue(MaintenanceDialog.Job.OTHER);
        bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());
        allCustomers = FXCollections.observableArrayList();
        filteredCustomers = FXCollections.observableArrayList();
        configureCustomerComboBox();
        configureScheduleControls();
        if (fixedCustomer == null) {
            loadCustomers();
        } else {
            // A ticket opened from a card is always tied to that customer's saved ID.
            customerPicker.setManaged(false);
            customerPicker.setVisible(false);
            customerIdentity.setText(CustomerSearchSupport.displayText(fixedCustomer));
            customerIdentity.setTooltip(new Tooltip(customerIdentity.getText()));
            customerIdentity.setManaged(true);
            customerIdentity.setVisible(true);
        }
        loadTechnicians();
    }

    void setDevices(List<CustomerDevice> devices, CustomerDevice selected) {
        if (fixedCustomer == null || devices.isEmpty()) return;
        equipmentBox.getItems().setAll(CustomerDevice.MISSING);
        equipmentBox.getItems().addAll(devices);
        equipmentBox.setValue(selected != null && devices.contains(selected) ? selected : CustomerDevice.MISSING);
        equipmentRow.setManaged(true);
        equipmentRow.setVisible(true);
    }

    private void configureScheduleControls() {
        datePicker.setValue(LocalDate.now());
        ObservableList<String> times = FXCollections.observableArrayList();
        for (int hour = 7; hour <= 21; hour++) {
            times.add(String.format("%02d:00", hour));
            if (hour < 21) times.add(String.format("%02d:30", hour));
        }
        startTimeComboBox.setItems(times);
        endTimeComboBox.setItems(FXCollections.observableArrayList(times));
        startTimeComboBox.setValue("09:00");
        endTimeComboBox.setValue("11:00");

        technicianComboBox.setConverter(new StringConverter<UserDTO>() {
            @Override public String toString(UserDTO user) { return user == null ? "" : user.getFullName(); }
            @Override public UserDTO fromString(String value) { return null; }
        });
    }

    private void loadTechnicians() {
        client.create(UserApi.class).getTechnicians().enqueue(new Callback<>() {
            @Override public void onResponse(Call<List<UserDTO>> call, Response<List<UserDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> technicianComboBox.setItems(FXCollections.observableArrayList(response.body())));
                }
            }
            @Override public void onFailure(Call<List<UserDTO>> call, Throwable t) { /* Optional assignment. */ }
        });
    }

    private void configureCustomerComboBox() {
        customerComboBox.setEditable(true);
        customerComboBox.setItems(filteredCustomers);
        customerComboBox.setConverter(new StringConverter<CustomerDTO>() {
            @Override
            public String toString(CustomerDTO customer) {
                return CustomerSearchSupport.displayText(customer);
            }

            @Override
            public CustomerDTO fromString(String string) {
                if (string == null || string.isEmpty())
                    return null;
                return allCustomers.stream()
                        .filter(c -> CustomerSearchSupport.displayText(c).equalsIgnoreCase(string.trim()))
                        .findFirst()
                        .orElse(null);
            }
        });

        customerComboBox.getEditor().setOnKeyReleased(event -> {
            if (event.getCode() == KeyCode.UP || event.getCode() == KeyCode.DOWN
                    || event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.TAB
                    || event.getCode() == KeyCode.ESCAPE) {
                return;
            }

            String query = customerComboBox.getEditor().getText();
            CustomerDTO selected = customerComboBox.getSelectionModel().getSelectedItem();
            if (selected != null && !CustomerSearchSupport.displayText(selected).equals(query)) {
                customerComboBox.getSelectionModel().clearSelection();
                customerComboBox.setValue(null);
                customerComboBox.getEditor().setText(query);
                customerComboBox.getEditor().positionCaret(query.length());
            }

            applyCustomerFilter(query, true);
        });
    }

    private void applyCustomerFilter(String query, boolean showSuggestions) {
        filteredCustomers.setAll(allCustomers.stream()
                .filter(customer -> CustomerSearchSupport.matches(customer, query))
                .toList());

        if (filteredCustomers.isEmpty()) {
            customerComboBox.hide();
        } else if (showSuggestions && !customerComboBox.isShowing()) {
            customerComboBox.show();
        }
    }

    private void loadCustomers() {
        CustomerApi api = client.create(CustomerApi.class);
        api.getAllCustomers().enqueue(new Callback<List<CustomerDTO>>() {
            @Override
            public void onResponse(Call<List<CustomerDTO>> call, Response<List<CustomerDTO>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    Platform.runLater(() -> {
                        allCustomers.setAll(response.body());
                        applyCustomerFilter(customerComboBox.getEditor().getText(), false);
                    });
                }
            }

            @Override
            public void onFailure(Call<List<CustomerDTO>> call, Throwable t) {
                // Silent failure or log
                t.printStackTrace();
            }
        });
    }

    @FXML
    private void handleCancel() {
        closeDialog();
    }

    @FXML
    private void handleAddCustomer() {
        try {
            javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(
                    getClass().getResource("/view/customer_dialog.fxml"),
                    ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control()));
            javafx.scene.Parent root = loader.load();
            CustomerDialogController dialogController = loader.getController();
            dialogController.setOnSaveSuccess((savedCustomer) -> {
                // Refresh customers and auto-select the new one
                loadCustomers();
                Platform.runLater(() -> {
                    // Wait a bit for the data to load then select the new customer
                    new Thread(() -> {
                        try {
                            Thread.sleep(500);
                            Platform.runLater(() -> {
                                allCustomers.stream()
                                        .filter(c -> c.getId().equals(savedCustomer.getId()))
                                        .findFirst()
                                        .ifPresent(c -> customerComboBox.setValue(c));
                            });
                        } catch (InterruptedException e) {
                            e.printStackTrace();
                        }
                    }).start();
                });
            });
            javafx.stage.Stage dialogStage = new javafx.stage.Stage();
            dialogStage.setTitle(bundle.getString("customer.dialog.title"));
            dialogStage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            dialogStage.initOwner(customerComboBox.getScene().getWindow());
            dialogStage.setScene(com.pusula.desktop.util.ThemeHelper.createDialogScene(root));
            com.pusula.desktop.util.ThemeHelper.configureDialogStage(dialogStage,
                    customerComboBox.getScene().getWindow(),
                    com.pusula.desktop.util.ThemeHelper.DialogProfile.FORM);
            dialogStage.showAndWait();
        } catch (Exception e) {
            e.printStackTrace();
            AlertHelper.showAlert(Alert.AlertType.ERROR, customerComboBox.getScene().getWindow(),
                    "Hata", "Müşteri formu açılamadı: " + e.getMessage());
        }
    }

    @FXML
    private void handleSave() {
        if (saveTicketButton.isDisabled()) return;
        CustomerDTO selectedCustomer = fixedCustomer != null ? fixedCustomer : customerComboBox.getValue();
        String description = descriptionField.getText();

        if (selectedCustomer == null) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, descriptionField.getScene().getWindow(),
                    "Eksik Bilgi", "Lütfen bir müşteri seçin.");
            return;
        }

        if (description.isBlank()) {
            AlertHelper.showAlert(Alert.AlertType.WARNING, descriptionField.getScene().getWindow(),
                    "Eksik Bilgi", "Servis açıklaması zorunludur.");
            return;
        }

        ServiceTicketDTO newTicket = new ServiceTicketDTO();
        newTicket.setCustomerId(selectedCustomer.getId());
        if (fixedCustomer != null && equipmentBox.getValue() != null) {
            newTicket.setEquipmentId(equipmentBox.getValue().id());
        }
        newTicket.setDescription(description);
        newTicket.setJobType(jobTypeBox.getValue().name());
        newTicket.setNotes(notesArea.getText());
        newTicket.setTechnicianPrivateNote(technicianPrivateNoteArea.getText());
        newTicket.setStatus("PENDING");

        if (datePicker.getValue() != null) {
            LocalTime start = LocalTime.parse(startTimeComboBox.getValue(), DateTimeFormatter.ofPattern("HH:mm"));
            LocalTime end = LocalTime.parse(endTimeComboBox.getValue(), DateTimeFormatter.ofPattern("HH:mm"));
            if (!end.isAfter(start)) {
                AlertHelper.showAlert(Alert.AlertType.WARNING, descriptionField.getScene().getWindow(),
                        "Geçersiz Saat Aralığı", "Bitiş saati başlangıç saatinden sonra olmalıdır.");
                return;
            }
            newTicket.setScheduledDate(LocalDateTime.of(datePicker.getValue(), start));
            newTicket.setScheduledEndDate(LocalDateTime.of(datePicker.getValue(), end));
        }
        UserDTO selectedTechnician = technicianComboBox.getValue();
        if (selectedTechnician != null) newTicket.setAssignedTechnicianId(selectedTechnician.getId());

        Window owner = saveTicketButton.getScene().getWindow();
        ServiceTicketApi api = client.create(ServiceTicketApi.class);
        saveTicketButton.setDisable(true);
        api.createTicket(newTicket).enqueue(new Callback<ServiceTicketDTO>() {
            @Override
            public void onResponse(Call<ServiceTicketDTO> call, Response<ServiceTicketDTO> response) {
                if (response.isSuccessful()) {
                    Platform.runLater(() -> {
                        closeDialog();
                        if (onSaveSuccess != null) onSaveSuccess.run();
                    });
                } else {
                    Platform.runLater(() -> {
                        saveTicketButton.setDisable(false);
                        AlertHelper.showAlert(Alert.AlertType.ERROR, owner,
                                "Hata", "Servis fişi oluşturulamadı: " + response.code());
                    });
                }
            }

            @Override
            public void onFailure(Call<ServiceTicketDTO> call, Throwable t) {
                Platform.runLater(() -> {
                    saveTicketButton.setDisable(false);
                    AlertHelper.showAlert(Alert.AlertType.ERROR, owner,
                            "Bağlantı Hatası", "Sunucuya bağlanılamadı: " + t.getMessage());
                });
            }
        });
    }

    private void closeDialog() {
        // The action bar stays attached even when the scrollable fields are no longer visible.
        var scene = saveTicketButton.getScene();
        if (scene != null && scene.getWindow() instanceof Stage stage) stage.close();
    }
}
