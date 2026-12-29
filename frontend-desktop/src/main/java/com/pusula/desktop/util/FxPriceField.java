package com.pusula.desktop.util;

import com.pusula.desktop.dto.FxPrice;
import java.math.BigDecimal;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Device price input. Only the original amount is editable; TRY is always derived. */
public final class FxPriceField extends VBox {
    private final ComboBox<String> code = new ComboBox<>();
    private final TextField amount = new TextField();
    private final TextField rate = new TextField();
    private final Label preview = new Label();
    private final HBox row = new HBox(6, amount, code, rate);

    public FxPriceField() {
        setSpacing(3);
        row.setAlignment(Pos.CENTER_LEFT);
        amount.setPromptText("Birim fiyat");
        amount.setPrefWidth(115);
        amount.setAccessibleText("Birim fiyat");
        HBox.setHgrow(amount, Priority.ALWAYS);
        code.getItems().setAll(FxPrice.CODES);
        code.setAccessibleText("Para birimi");
        code.setMinWidth(85);
        rate.setPrefWidth(110);
        rate.setAccessibleText("1 döviz biriminin TL karşılığı");
        preview.getStyleClass().add("hint-label");
        preview.setWrapText(true);
        getChildren().addAll(row, preview);
        rate.managedProperty().bind(rate.visibleProperty());
        code.managedProperty().bind(code.visibleProperty());
        preview.managedProperty().bind(preview.visibleProperty());
        code.valueProperty().addListener((o, old, next) -> {
            rate.clear();
            rate.setVisible(!"TRY".equals(next));
            rate.setPromptText("1 " + next + " kaç TL?");
            refresh();
        });
        amount.textProperty().addListener((o, old, next) -> refresh());
        rate.textProperty().addListener((o, old, next) -> refresh());
        code.setValue("TRY");
    }

    public void setCurrencyEnabled(boolean value) {
        code.setVisible(value);
        if (!value) code.setValue("TRY");
    }

    private void refresh() {
        preview.setVisible(rate.isVisible());
        if (!rate.isVisible()) return;
        try {
            preview.setText(String.format(Locale.forLanguageTag("tr-TR"), "TL karşılığı: %,.2f ₺", price().toTry()));
        } catch (IllegalArgumentException invalid) {
            preview.setText("Tutar ve TL kuru girin.");
        }
    }

    public void setPrice(BigDecimal lira, FxPrice fx) {
        code.setValue(fx == null ? "TRY" : fx.currency());
        var value = fx == null ? lira : fx.amount();
        amount.setText(value == null ? "" : value.stripTrailingZeros().toPlainString().replace('.', ','));
        rate.setText(fx == null ? "" : fx.rateText());
    }

    public FxPrice price() { return FxPrice.parse(code.getValue(), amount.getText(), rate.getText()); }
    public void clear() { setPrice(null, null); }
    public boolean isEmpty() { return amount.getText().isBlank(); }
    public void setRawValue(BigDecimal lira) { setPrice(lira, null); }
    public BigDecimal getRawValue() { return isEmpty() ? BigDecimal.ZERO : price().toTry(); }
}
