package com.pusula.desktop.controller;

import com.pusula.desktop.api.MaintenanceApi.Unit;
import com.pusula.desktop.dto.CustomerDTO;
import com.pusula.desktop.util.TableUiHelper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

final class CustomerMaintenancePane extends VBox {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu");
    private final TableView<Unit> table = new TableView<>();
    private final Label summary = new Label();
    private final Label placeholder = new Label();
    private final Button plan = new Button("Bakım planla");
    private final Runnable reload;
    private final Consumer<Long> showHistory;
    private CustomerDTO customer;

    CustomerMaintenancePane(Runnable reload, Consumer<Long> showHistory) {
        super(8);
        this.reload = reload;
        this.showHistory = showHistory;
        setMinSize(0, 0);
        summary.getStyleClass().add("section-caption");
        var refresh = new Button("Yenile");
        refresh.getStyleClass().add("btn-secondary");
        refresh.setOnAction(e -> reload.run());
        plan.getStyleClass().add("btn-primary");
        plan.setOnAction(e -> openPlan(null));
        var tools = new HBox(8, summary, TableUiHelper.horizontalSpacer(), refresh, plan);
        tools.setAlignment(Pos.CENTER_LEFT);

        table.setId("maintenanceTable");
        table.setMinSize(0, 0);
        table.setAccessibleText("Müşteri cihazları ve bakım tarihleri");
        table.getStyleClass().addAll("premium-table", "bordered-table", "customer-history");
        table.setPlaceholder(placeholder);
        var device = column("Cihaz", 126, 265, Unit::label);
        device.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String label, boolean empty) {
                super.updateItem(label, empty);
                setText(empty ? null : label);
                setTooltip(empty || label == null ? null : new Tooltip(label));
            }
        });
        table.getColumns().add(device);
        table.getColumns().add(dateColumn("Bakım tarihi", Unit::dueDate));
        table.getColumns().add(dateColumn("Hatırlatma", u -> booked(u) ? null : u.notifyOn()));
        var status = CustomerMaintenancePane.<Unit>column("Durum", 137, 156, Function.identity());
        status.setComparator(Comparator.comparing(CustomerMaintenancePane::statusLabel));
        status.setCellFactory(c -> new TableCell<>() {
            private final Label badge = new Label();
            @Override protected void updateItem(Unit row, boolean empty) {
                super.updateItem(row, empty);
                setGraphic(empty || row == null ? null : badge);
                if (empty || row == null) return;
                badge.setText(statusLabel(row));
                String style = booked(row) ? "completed" : switch (row.status()) {
                    case "OVERDUE" -> "cancelled";
                    case "UPCOMING" -> "pending";
                    case "PLANNED" -> "in-progress";
                    case null, default -> "neutral";
                };
                badge.getStyleClass().setAll("label", "status-badge", "status-badge-" + style);
                badge.setTooltip(new Tooltip(badge.getText()));
            }
        });
        table.getColumns().add(status);
        table.getColumns().add(actions());
        TableUiHelper.fitColumnsWhenPossible(table);
        setVgrow(table, Priority.ALWAYS);
        getChildren().addAll(tools, table);
        message("Bakım bilgileri yükleniyor…");
    }

    private static <T> TableColumn<Unit, T> column(String title, int min, int pref, Function<Unit, T> value) {
        var column = new TableColumn<Unit, T>(title);
        column.setMinWidth(min);
        column.setPrefWidth(pref);
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(value.apply(row.getValue())));
        return column;
    }

    private static TableColumn<Unit, LocalDate> dateColumn(String title, Function<Unit, String> field) {
        TableColumn<Unit, LocalDate> column = column(title, 112, 136, unit -> parse(field.apply(unit)));
        column.setComparator(Comparator.nullsLast(Comparator.naturalOrder()));
        column.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty ? null : date == null ? "—" : DATE.format(date));
            }
        });
        return column;
    }

    private TableColumn<Unit, Unit> actions() {
        TableColumn<Unit, Unit> actions = column("İşlemler", 180, 198, Function.identity());
        actions.setSortable(false);
        actions.setCellFactory(c -> new TableCell<>() {
            private final Button history = new Button("Geçmiş");
            private final Button change = new Button();
            private final HBox buttons = new HBox(6, history, change);
            {
                history.getStyleClass().add("btn-secondary");
                change.getStyleClass().add("btn-secondary");
                history.setOnAction(e -> {
                    if (getItem() != null) showHistory.accept(getItem().id());
                });
                change.setOnAction(e -> {
                    Unit row = getItem();
                    if (customer == null || row == null || booked(row)) return;
                    if (row.dueDate() == null) openPlan(row.id());
                    else CustomerMaintenanceDialogs.action(getScene().getWindow(), row,
                            customer.getName(), customer.getPhone(), reload);
                });
            }
            @Override protected void updateItem(Unit row, boolean empty) {
                super.updateItem(row, empty);
                setGraphic(empty || row == null ? null : buttons);
                if (empty || row == null) return;
                change.setManaged(!booked(row));
                change.setVisible(!booked(row));
                change.setText(row.dueDate() == null ? "Planla" : "Yönet");
                change.setTooltip(new Tooltip(row.dueDate() == null ? "Bakım planla" : "Randevu oluştur veya ertele"));
            }
        });
        return actions;
    }

    private void openPlan(Long unitId) {
        if (customer != null) CustomerMaintenanceDialogs.manual(getScene().getWindow(), customer, unitId, reload);
    }

    void render(CustomerDTO customer, List<Unit> units) {
        this.customer = customer;
        plan.setDisable(customer == null || customer.getId() == null);
        placeholder.setText("Henüz cihaz yok. Bakım planlarken yeni bir cihaz ekleyebilirsiniz.");
        var rows = units.stream().filter(u -> u.id() != null && customer != null &&
                Objects.equals(u.customerId(), customer.getId())).sorted(Comparator.comparing(
                        u -> parse(u.dueDate()), Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        table.getItems().setAll(rows);
        if (!table.getSortOrder().isEmpty()) table.sort();
        int count = reminderCount(rows);
        summary.setText(rows.size() + " cihaz  ·  " +
                (count == 0 ? "Bekleyen hatırlatma yok" : count + " bakım için arama bekleniyor"));
    }

    void message(String text) {
        customer = null;
        plan.setDisable(true);
        summary.setText("");
        table.getItems().clear();
        placeholder.setText(text);
    }

    static int reminderCount(List<Unit> units) {
        return (int) units.stream().filter(u -> !booked(u) && u.dueDate() != null &&
                ("OVERDUE".equals(u.status()) || "UPCOMING".equals(u.status()))).count();
    }

    static boolean booked(Unit unit) {
        return unit.bookedTicketId() != null || "BOOKED".equals(unit.status());
    }

    static String statusLabel(Unit unit) {
        if (booked(unit)) return unit.bookedTicketId() == null ? "Randevulu" : "Randevu #" + unit.bookedTicketId();
        return switch (unit.status()) {
            case "OVERDUE" -> "Gecikmiş";
            case "UPCOMING" -> "Aranacak";
            case "PLANNED" -> "Planlandı";
            case "NONE" -> "Plan yok";
            case null, default -> "—";
        };
    }

    static LocalDate parse(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try {
            return LocalDate.parse(iso);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
