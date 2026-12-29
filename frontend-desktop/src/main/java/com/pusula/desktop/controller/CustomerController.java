package com.pusula.desktop.controller;



import com.pusula.desktop.api.CustomerApi;

import com.pusula.desktop.dto.CustomerDTO;

import com.pusula.desktop.network.RetrofitClient;

import com.pusula.desktop.util.AlertHelper;

import com.pusula.desktop.util.ApiErrorHelper;


import com.pusula.desktop.util.TableUiHelper;

import com.pusula.desktop.util.ThemeHelper;

import com.pusula.desktop.util.UTF8Control;

import com.pusula.desktop.util.WhatsAppHelper;

import javafx.application.Platform;

import javafx.collections.FXCollections;

import javafx.collections.ObservableList;

import javafx.fxml.FXML;

import javafx.fxml.FXMLLoader;

import javafx.geometry.Pos;

import javafx.scene.control.Alert;

import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

import javafx.scene.control.Label;

import javafx.scene.control.ListCell;

import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;

import javafx.scene.Node;

import javafx.scene.layout.HBox;

import javafx.scene.layout.Priority;

import javafx.scene.layout.VBox;

import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;
import org.kordamp.ikonli.materialdesign2.MaterialDesignT;
import org.kordamp.ikonli.materialdesign2.MaterialDesignW;
import retrofit2.Call;
import retrofit2.Callback;

import retrofit2.Response;



import java.util.List;

import java.util.Locale;

import java.util.ResourceBundle;



public class CustomerController {



    @FXML private ListView<CustomerDTO> customersListView;

    @FXML private TextField searchField;

    @FXML private Label resultCountLabel;
    @FXML private Label phoneColumn;
    @FXML private Label addressColumn;

    @FXML private VBox emptyStateBox;
    @FXML private ProgressIndicator loadingIndicator;



    private final ObservableList<CustomerDTO> customerList = FXCollections.observableArrayList();

    private javafx.collections.transformation.FilteredList<CustomerDTO> filteredList;

    private ResourceBundle bundle;



    @FXML

    public void initialize() {

        bundle = ResourceBundle.getBundle("i18n.messages", Locale.forLanguageTag("tr-TR"), new UTF8Control());



        filteredList = new javafx.collections.transformation.FilteredList<>(customerList, p -> true);

        searchField.textProperty().addListener((o, ov, nv) -> updateSearch(nv));

        filteredList.addListener((javafx.collections.ListChangeListener<CustomerDTO>) c -> updateEmptyState());



        var wide = customersListView.widthProperty().greaterThanOrEqualTo(760);
        for (Label heading : List.of(phoneColumn, addressColumn)) {
            heading.visibleProperty().bind(wide);
            heading.managedProperty().bind(wide);
        }
        customersListView.setItems(filteredList);

        customersListView.setCellFactory(lv -> new CustomerCardCell());
        customersListView.setOnKeyPressed(event -> {
            if (event.getTarget() == customersListView && event.getCode() == javafx.scene.input.KeyCode.ENTER
                    && customersListView.getSelectionModel().getSelectedItem() != null) {
                handleEditCustomer(customersListView.getSelectionModel().getSelectedItem());
                event.consume();
            }
        });

        loadCustomers();

    }



    private void updateSearch(String query) {

        filteredList.setPredicate(customer -> {

            if (query == null || query.isBlank()) {

                return true;

            }

            String q = query.toLowerCase(Locale.forLanguageTag("tr-TR"));

            return (customer.getName() != null && customer.getName().toLowerCase(Locale.forLanguageTag("tr-TR")).contains(q))

                    || (customer.getPhone() != null && customer.getPhone().toLowerCase().contains(q));

        });

    }



    private void updateEmptyState() {

        boolean empty = filteredList.isEmpty();

        emptyStateBox.setVisible(empty);

        emptyStateBox.setManaged(empty);

        customersListView.setVisible(!empty);

        resultCountLabel.setText(filteredList.size() + " sonuç");

    }



    private class CustomerCardCell extends ListCell<CustomerDTO> {
        private final HBox card = new HBox();
        private final Label avatar = new Label();
        private final Label nameLabel = new Label();
        private final Label metaLabel = new Label();
        private final Label phoneLabel = new Label();
        private final Label addressLabel = new Label();
        private final Button whatsAppBtn = new Button();

        CustomerCardCell() {
            setPrefWidth(0);
            card.prefWidthProperty().bind(widthProperty());
            card.getStyleClass().add("customer-card");
            card.setAlignment(Pos.CENTER_LEFT);

            avatar.getStyleClass().add("customer-avatar");
            avatar.setAlignment(Pos.CENTER);
            nameLabel.getStyleClass().add("customer-card-name");
            metaLabel.getStyleClass().add("customer-card-meta");
            metaLabel.visibleProperty().bind(phoneColumn.visibleProperty().not());
            metaLabel.managedProperty().bind(metaLabel.visibleProperty());
            VBox content = new VBox(3, nameLabel, metaLabel);
            content.setAlignment(Pos.CENTER_LEFT);
            content.setMinWidth(0);
            HBox.setHgrow(content, Priority.ALWAYS);
            HBox identity = new HBox(12, avatar, content);
            identity.setAlignment(Pos.CENTER_LEFT);
            identity.setMinWidth(0);
            identity.setPrefWidth(0);
            HBox.setHgrow(identity, Priority.ALWAYS);

            phoneLabel.getStyleClass().add("customer-phone-column");
            addressLabel.getStyleClass().add("customer-card-meta");
            for (Label field : List.of(phoneLabel, addressLabel)) {
                field.visibleProperty().bind(phoneColumn.visibleProperty());
                field.managedProperty().bind(field.visibleProperty());
            }
            addressLabel.setMinWidth(0);
            addressLabel.setPrefWidth(0);
            addressLabel.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(addressLabel, Priority.ALWAYS);

            whatsAppBtn.setGraphic(FontIcon.of(MaterialDesignW.WHATSAPP, 19));
            whatsAppBtn.getStyleClass().add("btn-whatsapp-icon");
            whatsAppBtn.setTooltip(new Tooltip("WhatsApp"));
            whatsAppBtn.setAccessibleText("Müşteriyle WhatsApp üzerinden iletişim kur");
            whatsAppBtn.setOnAction(e -> {
                CustomerDTO customer = getItem();
                if (customer != null && customer.getPhone() != null) {
                    WhatsAppHelper.openWhatsApp(customer.getPhone());
                    e.consume();
                }
            });

            MenuItem editBtn = new MenuItem(bundle.getString("customer.action.edit"),
                    FontIcon.of(MaterialDesignP.PENCIL_OUTLINE, 16));
            MenuItem deleteBtn = new MenuItem(bundle.getString("customer.action.delete"),
                    FontIcon.of(MaterialDesignT.TRASH_CAN_OUTLINE, 16));
            deleteBtn.getStyleClass().add("destructive-menu-item");
            MenuButton options = new MenuButton("", FontIcon.of(MaterialDesignD.DOTS_HORIZONTAL, 20),
                    editBtn, deleteBtn);
            options.setAccessibleText("Müşteri işlemleri");
            options.setTooltip(new Tooltip("Müşteri işlemleri"));
            options.getStyleClass().add("customer-options");
            editBtn.setOnAction(e -> {
                if (getItem() != null) handleEditCustomer(getItem());
                e.consume();
            });
            deleteBtn.setOnAction(e -> {
                if (getItem() != null) handleDeleteCustomer(getItem());
                e.consume();
            });

            HBox actions = new HBox(6, whatsAppBtn, options);
            actions.setAlignment(Pos.CENTER_RIGHT);
            actions.getStyleClass().add("customer-actions-column");
            card.getChildren().addAll(identity, phoneLabel, addressLabel, actions);
            card.setOnMouseClicked(e -> {
                if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY
                        || isEmpty() || getItem() == null || isButtonTarget(e.getTarget())) return;
                customersListView.getSelectionModel().select(getItem());
                handleEditCustomer(getItem());
            });
        }

        @Override
        protected void updateItem(CustomerDTO customer, boolean empty) {
            super.updateItem(customer, empty);
            setText(null);
            if (empty || customer == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }

            String displayName = TableUiHelper.toTitleCase(customer.getName());
            int lastSpace = displayName.lastIndexOf(' ');
            avatar.setText(TableUiHelper.avatarLetter(displayName)
                    + (lastSpace < 0 ? "" : TableUiHelper.avatarLetter(displayName.substring(lastSpace + 1))));
            nameLabel.setText(displayName);

            boolean hasPhone = customer.getPhone() != null && !customer.getPhone().isBlank();
            phoneLabel.setText(hasPhone ? customer.getPhone() : "—");
            String address = customer.getAddress();
            addressLabel.setText(address == null || address.isBlank() ? "—" : address.replaceAll("\\R+", " "));
            metaLabel.setText(phoneLabel.getText() + "  ·  " + addressLabel.getText());
            setAccessibleText(displayName + ", " + metaLabel.getText());
            whatsAppBtn.setVisible(hasPhone);
            whatsAppBtn.setManaged(hasPhone);
            setGraphic(card);
        }
    }



    private void handleEditCustomer(CustomerDTO customer) {

        try {

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/customer_detail.fxml"), bundle);

            javafx.scene.Parent root = loader.load();

            CustomerDetailController controller = loader.getController();

            controller.setCustomer(customer);

            controller.setOnSaveSuccess(this::loadCustomers);

            javafx.stage.Stage stage = new javafx.stage.Stage();

            stage.setTitle(bundle.getString("customer.details.title"));

            stage.setScene(ThemeHelper.createDialogScene(root));
            stage.initOwner(customersListView.getScene().getWindow());
            ThemeHelper.configureDialogStage(stage, customersListView.getScene().getWindow(),
                    ThemeHelper.DialogProfile.DETAIL);

            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);

            stage.showAndWait();

        } catch (Exception e) {

            e.printStackTrace();

            AlertHelper.showAlert(Alert.AlertType.ERROR, customersListView.getScene().getWindow(),

                    "Hata", "Müşteri detayları açılamadı: " + e.getMessage());

        }

    }



    @FXML

    private void handleRefresh() {

        loadCustomers();

    }



    @FXML

    private void handleAddCustomer() {

        try {

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/customer_dialog.fxml"), bundle);

            javafx.scene.Parent root = loader.load();

            CustomerDialogController controller = loader.getController();

            controller.setOnSaveSuccess(saved -> loadCustomers());

            javafx.stage.Stage stage = new javafx.stage.Stage();

            stage.setTitle("Yeni Müşteri");

            stage.setScene(ThemeHelper.createDialogScene(root));
            stage.initOwner(customersListView.getScene().getWindow());
            ThemeHelper.configureDialogStage(stage, customersListView.getScene().getWindow(),
                    ThemeHelper.DialogProfile.FORM);

            stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);

            stage.showAndWait();

        } catch (Exception e) {

            e.printStackTrace();

            AlertHelper.showAlert(Alert.AlertType.ERROR, customersListView.getScene().getWindow(),

                    "Hata", "Müşteri formu açılamadı: " + e.getMessage());

        }

    }



    private void loadCustomers() {
        setLoading(true);

        CustomerApi api = RetrofitClient.getClient().create(CustomerApi.class);

        api.getAllCustomers().enqueue(new Callback<>() {

            @Override

            public void onResponse(Call<List<CustomerDTO>> call, Response<List<CustomerDTO>> response) {

                if (response.isSuccessful() && response.body() != null) {

                    Platform.runLater(() -> {
                        setLoading(false);

                        customerList.clear();

                        customerList.addAll(response.body());

                        updateEmptyState();

                    });

                } else {

                    Platform.runLater(() -> {
                        setLoading(false);
                        AlertHelper.showAlert(Alert.AlertType.ERROR,

                            customersListView.getScene().getWindow(), "Hata",

                            "Müşteriler yüklenemedi: " + response.code());
                    });

                }

            }



            @Override

            public void onFailure(Call<List<CustomerDTO>> call, Throwable t) {

                Platform.runLater(() -> {
                    setLoading(false);
                    AlertHelper.showAlert(Alert.AlertType.ERROR,

                        customersListView.getScene().getWindow(), "Bağlantı Hatası",

                        "Sunucuya bağlanılamadı: " + t.getMessage());
                });

            }

        });

    }

    private boolean isButtonTarget(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        while (node != null) {
            if (node instanceof javafx.scene.control.ButtonBase) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private void handleDeleteCustomer(CustomerDTO customer) {
        if (customer == null || customer.getId() == null) {
            return;
        }

        String customerName = customer.getName() == null || customer.getName().isBlank()
                ? bundle.getString("customer.delete.unnamed")
                : customer.getName();
        String message = java.text.MessageFormat.format(
                bundle.getString("customer.delete.confirm"), customerName);
        if (!AlertHelper.showConfirmation(customersListView.getScene().getWindow(),
                bundle.getString("customer.delete.title"), message)) {
            return;
        }

        setLoading(true);
        CustomerApi api = RetrofitClient.getClient().create(CustomerApi.class);
        api.deleteCustomer(customer.getId()).enqueue(new Callback<>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                Platform.runLater(() -> {
                    setLoading(false);
                    if (response.isSuccessful()) {
                        customerList.removeIf(item -> customer.getId().equals(item.getId()));
                        updateEmptyState();
                        AlertHelper.showSuccess(customersListView.getScene().getWindow(),
                                bundle.getString("customer.delete.success.title"),
                                bundle.getString("customer.delete.success"));
                        return;
                    }

                    String error = ApiErrorHelper.message(response,
                            bundle.getString("customer.delete.failed"));
                    AlertHelper.showAlert(Alert.AlertType.ERROR,
                            customersListView.getScene().getWindow(),
                            bundle.getString("customer.delete.failed.title"), error);
                });
            }

            @Override
            public void onFailure(Call<Void> call, Throwable throwable) {
                Platform.runLater(() -> {
                    setLoading(false);
                    AlertHelper.showAlert(Alert.AlertType.ERROR,
                            customersListView.getScene().getWindow(),
                            bundle.getString("common.connection_error"),
                            bundle.getString("customer.delete.network_error") + " " + throwable.getMessage());
                });
            }
        });
    }

    private void setLoading(boolean loading) {
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
        customersListView.setDisable(loading);
    }

}


