package com.pusula.backend.entity;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Original unit amount and TRY per unit of currency. Null in storage means plain TRY. */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class FxPrice {
    private String currency;
    private BigDecimal amount;
    private BigDecimal rate;

    private static final Set<String> CODES = Set.of("USD", "EUR", "GBP", "TRY");
    private static final BigDecimal LIMIT = new BigDecimal("10000000000");

    public BigDecimal toTry() {
        if (currency == null || !CODES.contains(currency) || amount == null || amount.signum() < 0
                || amount.compareTo(LIMIT) >= 0 || amount.stripTrailingZeros().scale() > 2)
            throw new IllegalArgumentException("Para birimi veya birim fiyat geçersiz.");
        if (rate == null || rate.signum() <= 0 || rate.compareTo(new BigDecimal("1000000")) >= 0
                || rate.stripTrailingZeros().scale() > 6
                || ("TRY".equals(currency) && rate.compareTo(BigDecimal.ONE) != 0))
            throw new IllegalArgumentException("Kur pozitif ve en fazla 6 ondalıklı olmalıdır.");
        var value = amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        if (value.compareTo(LIMIT) >= 0 || (value.signum() == 0 && amount.signum() != 0))
            throw new IllegalArgumentException("TL karşılığı izin verilen fiyat aralığının dışında.");
        return value;
    }

    /** Never trust a client-supplied conversion; an explicit TRY input clears a previous snapshot. */
    public static FxPrice resolve(FxPrice input, BigDecimal lira, FxPrice previous) {
        if (input == null && previous == null) return null;
        var price = input == null ? previous : input;
        if (price.toTry().compareTo(lira) != 0)
            throw new IllegalArgumentException("TL fiyatı ile döviz karşılığı uyuşmuyor. Tutarı ve kuru kontrol edin.");
        return "TRY".equals(price.currency) ? null : price;
    }
}
