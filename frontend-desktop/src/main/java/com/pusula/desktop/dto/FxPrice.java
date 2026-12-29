package com.pusula.desktop.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

public record FxPrice(String currency, BigDecimal amount, BigDecimal rate) {
    public static final List<String> CODES = List.of("TRY", "USD", "EUR", "GBP");
    private static final Locale TR = Locale.forLanguageTag("tr-TR");

    public static FxPrice parse(String code, String amountText, String rateText) {
        if (!CODES.contains(code) || !amountText.trim().matches("[0-9]{1,10}([.,][0-9]{1,2})?"))
            throw new IllegalArgumentException("Geçerli bir fiyat girin (en fazla 2 ondalık).");
        String raw = "TRY".equals(code) ? "1" : rateText.trim().replace(',', '.');
        if (!raw.matches("[0-9]{1,6}(\\.[0-9]{1,6})?") || new BigDecimal(raw).signum() <= 0)
            throw new IllegalArgumentException("1 " + code + " için geçerli TL kuru girin (en fazla 6 ondalık).");
        var value = new FxPrice(code, new BigDecimal(amountText.trim().replace(',', '.')), new BigDecimal(raw));
        if (value.toTry().precision() > 12 || (value.amount.signum() > 0 && value.toTry().signum() == 0))
            throw new IllegalArgumentException("TL karşılığı izin verilen fiyat aralığının dışında.");
        return value;
    }

    public BigDecimal toTry() { return amount.multiply(rate).setScale(2, RoundingMode.HALF_UP); }

    public String display(int quantity) {
        return String.format(TR, "%,.2f %s", amount.multiply(BigDecimal.valueOf(quantity)), currency);
    }

    public String rateText() { return rate.stripTrailingZeros().toPlainString().replace('.', ','); }

    public static String show(FxPrice fx, BigDecimal lira) {
        if (lira == null) return "-";
        return fx != null && !"TRY".equals(fx.currency) ? fx.display(1) : String.format(TR, "%,.2f ₺", lira);
    }
}
