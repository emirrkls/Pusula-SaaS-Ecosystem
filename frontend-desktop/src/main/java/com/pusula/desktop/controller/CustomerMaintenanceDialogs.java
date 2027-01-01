package com.pusula.desktop.controller;

import com.pusula.desktop.api.MaintenanceApi;
import com.pusula.desktop.api.MaintenanceApi.Change;
import com.pusula.desktop.api.MaintenanceApi.Manual;
import com.pusula.desktop.api.MaintenanceApi.Unit;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.AlertHelper;
import com.pusula.desktop.util.ApiErrorHelper;
import com.pusula.desktop.util.SessionManager;
import com.pusula.desktop.util.ThemeHelper;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.converter.LocalDateStringConverter;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.function.Consumer;

import static com.pusula.desktop.controller.CustomerMaintenancePane.*;

/** Shared by the maintenance office and the individual customer card. */
final class CustomerMaintenanceDialogs {
    private static final ZoneId OFFICE = ZoneId.of("Europe/Istanbul");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm");
    private final String session = SessionManager.getToken();
    private final MaintenanceApi api = RetrofitClient.getClient().create(MaintenanceApi.class);
    private final Dialog<ButtonType> dialog = new Dialog<>();
    private final VBox fields = new VBox(10);
    private final Label notice = caption("");
    private final Button submit;
    private boolean busy;

    private CustomerMaintenanceDialogs(Window owner, String title, String action) {
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        var apply = new ButtonType(action, ButtonBar.ButtonData.OTHER);
        var pane = dialog.getDialogPane();
        pane.getButtonTypes().setAll(ButtonType.CANCEL, apply);
        submit = (Button) pane.lookupButton(apply);
        pane.setContent(new VBox(12, fields, notice));
        ThemeHelper.applyToDialog(dialog, owner, ThemeHelper.DialogProfile.FORM);
        dialog.setOnCloseRequest(e -> { if (busy) e.consume(); });
    }

    private static Label caption(String text) {
        var label = new Label(text);
        label.getStyleClass().add("section-caption");
        label.setWrapText(true);
        return label;
    }

    private static DatePicker picker(LocalDate date) {
        var picker = new DatePicker(date);
        picker.setConverter(new LocalDateStringConverter(DATE, DATE));
        picker.setEditable(false);
        picker.setMaxWidth(Double.MAX_VALUE);
        return picker;
    }

    private void show(Runnable save) {
        submit.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            if (!busy && current()) save.run();
        });
        dialog.showAndWait();
    }

    private boolean current() {
        if (session != null && Objects.equals(session, SessionManager.getToken())
                && SessionManager.isAdmin() && SessionManager.hasFeature("SERVICE_TICKETS")) return true;
        dialog.close();
        return false;
    }

    private <T> void request(Call<T> call, Consumer<T> success) {
        if (busy || !current()) return;
        boolean restoreDisabled = submit.isDisabled();
        busy = true;
        fields.setDisable(true);
        submit.setDisable(true);
        notice.setText("İşleniyor…");
        call.enqueue(new Callback<>() {
            private void finish(T value, String error) {
                Platform.runLater(() -> {
                    busy = false;
                    if (!dialog.isShowing() || !current()) return;
                    fields.setDisable(false);
                    notice.setText(error);
                    if (value != null) success.accept(value);
                    else submit.setDisable(restoreDisabled);
                });
            }
            @Override public void onResponse(Call<T> c, Response<T> response) {
                if (response.isSuccessful() && response.body() != null) finish(response.body(), "");
                else finish(null, ApiErrorHelper.message(response, "İşlem tamamlanamadı. Bilgileri yenileyip tekrar deneyin."));
            }
            @Override public void onFailure(Call<T> c, Throwable t) {
                finish(null, "Bağlantı kurulamadı. Kayıt durumunu kontrol etmek için listeyi yenileyin.");
            }
        });
    }

    private void save(Call<MaintenanceApi.Result> call, Runnable updated) {
        request(call, result -> {
            dialog.close();
            updated.run();
        });
    }

    static void manual(Window owner, CustomerDTO customer, Long selectedId, Runnable updated) {
        var form = new CustomerMaintenanceDialogs(owner, "Bakım planla", "Planı kaydet");
        var unit = new ComboBox<Unit>();
        unit.setMaxWidth(Double.MAX_VALUE);
        unit.setPromptText("Cihaz seçin");
        var fresh = new Unit(null, 0, customer.getId(), null, null, "Yeni cihaz", null, null, null, null);
        var name = new TextField();
        name.setPromptText("Örn. Salon · Split klima");
        name.visibleProperty().bind(unit.valueProperty().isEqualTo(fresh));
        name.managedProperty().bind(name.visibleProperty());
        var date = picker(LocalDate.now(OFFICE).plusDays(1));
        var lead = new Spinner<Integer>(0, 365, 7);
        var refresh = new Button("Cihazları yenile");
        var heading = new HBox(8, new Label("Müşteri cihazı"), refresh);
        heading.setAlignment(Pos.CENTER_LEFT);
        form.fields.getChildren().addAll(caption(customer.getName()), heading, unit, name,
                new Label("Sonraki bakım tarihi"), date, new Label("Kaç gün önce ofise bildirilsin?"), lead,
                caption("Hatırlatma yalnızca ofise iletilir. Müşteriye mesaj gönderilmez ve iş emri açılmaz."));
        form.submit.setDisable(true);
        refresh.setOnAction(e -> {
            form.submit.setDisable(true);
            unit.getItems().clear();
            form.request(form.api.customerUnits(customer.getId()), rows -> {
                unit.getItems().add(fresh);
                unit.getItems().addAll(rows.stream().filter(r -> Objects.equals(r.customerId(), customer.getId())
                        && r.id() != null && !booked(r) && r.dueDate() == null).toList());
                Unit selection = selectedId == null ? fresh : unit.getItems().stream()
                        .filter(r -> selectedId.equals(r.id())).findFirst().orElse(null);
                unit.setValue(selection);
                if (selection == null) {
                    form.notice.setText("Bu cihazın bakım durumu değişti. Kartı yenileyip tekrar deneyin.");
                } else form.submit.setDisable(false);
            });
        });
        form.dialog.setOnShowing(e -> refresh.fire());
        form.show(() -> {
            var selected = unit.getValue();
            var text = name.getText().strip();
            if (selected == null || (selected == fresh && (text.isEmpty() || text.length() > 160))) {
                form.notice.setText("Kayıtlı bir cihaz seçin veya en fazla 160 karakterlik bir cihaz adı girin.");
                return;
            }
            if (date.getValue() == null || !date.getValue().isAfter(LocalDate.now(OFFICE))) {
                form.notice.setText("Bugünden sonraki bir bakım tarihini seçin.");
                return;
            }
            var plan = new Manual(customer.getId(), selected.id(), selected == fresh ? text : null,
                    date.getValue().toString(), lead.getValue());
            form.save(form.api.manual(plan), updated);
        });
    }

    static void action(Window owner, Unit unit, String name, String phone, Runnable updated) {
        if (booked(unit) || unit.dueDate() == null) return;
        var form = new CustomerMaintenanceDialogs(owner, "Bakım yönetimi", "Devam et");
        LocalDate due = parse(unit.dueDate());
        LocalDate today = LocalDate.now(OFFICE);
        var date = picker(due != null && due.isAfter(today) ? due : today.plusDays(1));
        var book = new RadioButton("Randevu oluştur");
        var postpone = new RadioButton("Bakımı ertele");
        var group = new ToggleGroup();
        group.getToggles().addAll(book, postpone);
        var hour = new Spinner<Integer>(0, 23, 9);
        var minute = new Spinner<Integer>(0, 59, 0);
        var time = new HBox(8, new Label("Saat"), hour, new Label("Dakika"), minute);
        time.setAlignment(Pos.CENTER_LEFT);
        time.visibleProperty().bind(book.selectedProperty());
        time.managedProperty().bind(time.visibleProperty());
        form.fields.getChildren().addAll(new Label(name + " · " + Objects.toString(phone, "Telefon kayıtlı değil")),
                caption(unit.label() + "  ·  " + (due == null ? "—" : DATE.format(due))),
                new HBox(18, book, postpone), new Label("Yeni tarih"), date, time,
                caption("Randevu onaylandığında yeni bir iş emri açılır. Erteleme yalnızca bakım tarihini değiştirir."));
        form.show(() -> {
            if (group.getSelectedToggle() == null || date.getValue() == null) {
                form.notice.setText("İşlemi ve tarihi seçin.");
                return;
            }
            boolean booking = book.isSelected();
            var chosen = date.getValue().atTime(hour.getValue(), minute.getValue());
            Change change = changeFor(unit, booking, chosen, LocalDateTime.now(OFFICE));
            if (change == null) {
                form.notice.setText(booking ? "İleri bir tarih ve saat seçin."
                        : "Bugünden ve mevcut bakım tarihinden sonraki bir günü seçin.");
                return;
            }
            String title = booking ? "Bakım için iş emri açılsın mı?" : "Bakım ertelensin mi?";
            String detail = name + " · " + unit.label() + "\n" + (booking ? WHEN.format(chosen) : DATE.format(chosen));
            if (AlertHelper.showConfirmation(form.dialog.getDialogPane().getScene().getWindow(), title, detail)) {
                form.save(form.api.change(unit.id(), booking ? "book" : "postpone", change), updated);
            }
        });
    }

    static Change changeFor(Unit unit, boolean booking, LocalDateTime chosen, LocalDateTime now) {
        var due = parse(unit.dueDate());
        if (booked(unit) || due == null || !chosen.isAfter(now)) return null;
        var day = chosen.toLocalDate();
        if (!booking && (!day.isAfter(now.toLocalDate()) || !day.isAfter(due))) return null;
        return new Change(unit.revision(), unit.sourceTicketId(),
                booking ? null : day.toString(), booking ? chosen.toString() : null);
    }
}
