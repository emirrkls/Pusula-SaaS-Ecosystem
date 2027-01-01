package com.pusula.desktop.controller;

import com.pusula.desktop.api.CurrentAccountApi;
import com.pusula.desktop.dto.CurrentAccountDTO;
import com.pusula.desktop.dto.CurrentAccountHistoryDTO;
import com.pusula.desktop.dto.CurrentAccountHistoryDTO.Transaction;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.SessionManager;
import com.pusula.desktop.util.TableUiHelper;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** The customer's own ledger, independent of ticket and device filters. */
final class CustomerBalancePane extends VBox {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu");
    private final Label charged = new Label();
    private final Label paid = new Label();
    private final Label remaining = new Label();
    private final Label details = new Label();
    private final Label placeholder = new Label();
    private final TableView<Transaction> movements = new TableView<>();
    private final Button reload = new Button("Yenile");
    private Call<?> pending;
    private Long customerId;

    CustomerBalancePane() {
        super(8);
        getStyleClass().add("customer-balance");
        setMinSize(0, 0);
        HBox metrics = new HBox(8,
                metric("Toplam borçlandırma", charged, "ticket-summary-value"),
                metric("Toplam tahsilat", paid, "ticket-summary-value-success"),
                metric("Kalan bakiye", remaining, "ticket-summary-value-warning"));

        details.getStyleClass().add("section-caption");
        details.setMinWidth(0);
        details.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(details, Priority.ALWAYS);
        reload.getStyleClass().add("btn-secondary");
        reload.setOnAction(event -> load(customerId));
        HBox toolbar = new HBox(8, details, reload);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        movements.setMinSize(0, 0);
        movements.setAccessibleText("Müşteri cari hareketleri");
        movements.getStyleClass().addAll("premium-table", "bordered-table");
        movements.setPlaceholder(placeholder);
        movements.getColumns().setAll(List.of(
                column("Tarih", 102, t -> t.getEffectiveDate() == null ? "—" : DATE.format(t.getEffectiveDate())),
                column("İşlem", 120, t -> typeName(t.getType())),
                column("Açıklama", 140, t -> Objects.toString(t.getDescription(), "—")),
                column("Tutar", 126, t -> signed(t.getAmount())),
                column("Bakiye", 126, t -> currency(t.getBalanceAfter()))));
        TableUiHelper.fitColumnsWhenPossible(movements);
        VBox.setVgrow(movements, Priority.ALWAYS);
        getChildren().addAll(metrics, toolbar, movements);
        reset();
    }

    private static VBox metric(String title, Label value, String style) {
        Label caption = new Label(title);
        caption.getStyleClass().add("section-caption");
        value.getStyleClass().addAll("balance-metric", style);
        VBox box = new VBox(3, caption, value);
        box.getStyleClass().addAll("form-card", "ticket-summary-card");
        box.setMinWidth(0);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static TableColumn<Transaction, String> column(String title, int min, Function<Transaction, String> text) {
        TableColumn<Transaction, String> col = new TableColumn<>(title);
        col.setMinWidth(min);
        col.setPrefWidth(min);
        col.setSortable(false); // Keep each running balance in ledger order.
        col.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
        col.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty ? null : value);
                setTooltip(empty || value == null ? null : new Tooltip(value));
            }
        });
        return col;
    }

    void reset() {
        if (pending != null) pending.cancel();
        pending = null;
        customerId = null;
        movements.getItems().clear();
        charged.setText("—");
        paid.setText("—");
        remaining.setText("—");
        placeholder.setText("");
        details.setText("Cari hesap hareketleri");
        details.setTooltip(null);
        reload.setDisable(true);
    }

    static boolean allowed() {
        return SessionManager.isAdmin() && SessionManager.hasFeature("FINANCE_MODULE");
    }

    void load(Long id) {
        reset();
        if (id == null || !allowed()) return;
        customerId = id;
        placeholder.setText("Cari hesap yükleniyor…");
        CurrentAccountApi api = RetrofitClient.getClient().create(CurrentAccountApi.class);
        request(api.getByCustomer(id), response -> {
            if (response.code() == 404) {
                message("Bu müşterinin cari hesabı yok.");
            } else if (response.code() == 500) {
                // Older servers return an entity with lazy relations for by-customer.
                // The finance list returns DTOs and is scoped to the same company.
                request(api.getAll(), list -> {
                    if (!list.isSuccessful() || list.body() == null) {
                        message("Cari hesap yüklenemedi.");
                        return;
                    }
                    list.body().stream().filter(a -> id.equals(a.getCustomerId())).findFirst()
                            .ifPresentOrElse(a -> loadHistory(api, a), () -> message("Bu müşterinin cari hesabı yok."));
                });
            } else if (response.isSuccessful() && response.body() != null) {
                loadHistory(api, response.body());
            } else {
                message("Cari hesap yüklenemedi.");
            }
        });
    }

    private void loadHistory(CurrentAccountApi api, CurrentAccountDTO account) {
        if (account.getId() == null
                || account.getCompanyId() != null && !account.getCompanyId().equals(SessionManager.getCompanyId())
                || account.getCustomerId() != null && !customerId.equals(account.getCustomerId())) {
            message("Cari hesap doğrulanamadı.");
            return;
        }
        remaining.setText(currency(account.getBalance()));
        request(api.getHistory(account.getId()), response -> {
            CurrentAccountHistoryDTO history = response.body();
            if (!response.isSuccessful() || history == null || history.getTransactions() == null) {
                message("Cari hareketler yüklenemedi.");
                return;
            }
            if (!account.getId().equals(history.getAccountId()) || !customerId.equals(history.getCustomerId())) {
                remaining.setText("—");
                message("Cari hareketler doğrulanamadı.");
                return;
            }
            var rows = history.getTransactions();
            var totals = Totals.from(rows);
            charged.setText(currency(totals.charges()));
            paid.setText(currency(totals.payments()));
            remaining.setText(currency(history.getCurrentBalance() != null ? history.getCurrentBalance() : account.getBalance()));
            details.setText(rows.size() + " hareket   ·   İndirim " + currency(totals.discounts())
                    + "   ·   Geri alınan borç " + currency(totals.reversals())
                    + "   ·   Düzeltme " + signed(totals.adjustments()));
            details.setTooltip(new Tooltip(details.getText()));
            message("Henüz cari hareket yok.");
            movements.getItems().setAll(rows);
        });
    }

    private void message(String text) {
        placeholder.setText(text);
        reload.setDisable(false);
    }

    private <T> void request(Call<T> call, Consumer<Response<T>> success) {
        pending = call;
        long revision = SessionManager.getSupportRevision();
        call.enqueue(new Callback<>() {
            @Override public void onResponse(Call<T> request, Response<T> response) {
                finish(() -> success.accept(response));
            }

            @Override public void onFailure(Call<T> request, Throwable failure) {
                finish(() -> message("Cari bilgiler yüklenemedi. Yeniden deneyin."));
            }

            private void finish(Runnable action) {
                Platform.runLater(() -> {
                    if (pending != call) return;
                    pending = null;
                    if (revision != SessionManager.getSupportRevision() || !allowed()) reset();
                    else action.run();
                });
            }
        });
    }

    // Match FinanceController's gross charges and collections. Discounts and
    // reversals reduce the account balance but are never customer payments.
    record Totals(BigDecimal charges, BigDecimal payments, BigDecimal discounts,
                  BigDecimal reversals, BigDecimal adjustments) {
        static Totals from(List<Transaction> rows) {
            BigDecimal charges = BigDecimal.ZERO, payments = BigDecimal.ZERO, discounts = BigDecimal.ZERO;
            BigDecimal reversals = BigDecimal.ZERO, adjustments = BigDecimal.ZERO;
            for (var row : rows) {
                BigDecimal value = row.getAmount();
                if (value == null || row.getType() == null) continue;
                switch (row.getType()) {
                    case "CHARGE" -> charges = charges.add(value);
                    case "PAYMENT" -> payments = payments.subtract(value);
                    case "DISCOUNT" -> discounts = discounts.subtract(value);
                    case "REVERSAL" -> reversals = reversals.subtract(value);
                    case "ADJUSTMENT" -> adjustments = adjustments.add(value);
                }
            }
            return new Totals(charges, payments, discounts, reversals, adjustments);
        }
    }

    private static String typeName(String type) {
        return switch (Objects.toString(type, "")) {
            case "CHARGE" -> "Borçlandırma";
            case "PAYMENT" -> "Tahsilat";
            case "DISCOUNT" -> "İndirim";
            case "REVERSAL" -> "Borç iptali";
            case "ADJUSTMENT" -> "Düzeltme";
            default -> "Diğer";
        };
    }

    private static String currency(BigDecimal value) {
        return value == null ? "—" : TableUiHelper.formatCurrency(value);
    }

    private static String signed(BigDecimal value) {
        return value != null && value.signum() > 0 ? "+" + currency(value) : currency(value);
    }
}
