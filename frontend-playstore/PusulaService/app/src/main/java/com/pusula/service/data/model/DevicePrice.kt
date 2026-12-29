package com.pusula.service.data.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

data class FxPrice(val currency: String, val amount: BigDecimal, val rate: BigDecimal) {
    fun lira(): BigDecimal = amount.multiply(rate).setScale(2, RoundingMode.HALF_UP)
    fun display(qty: Int = 1) = "%,.2f %s".format(
        Locale.forLanguageTag("tr-TR"), amount.multiply(qty.toBigDecimal()), currency
    )
    fun rateText() = rate.stripTrailingZeros().toPlainString().replace('.', ',')
}

data class DevicePriceChange(val buyingFx: FxPrice, val sellingFx: FxPrice)

data class PriceDraft(val currency: String = "TRY", val amount: String = "", val rate: String = "") {
    companion object {
        val codes = listOf("TRY", "USD", "EUR", "GBP")
        private val money = Regex("[0-9]{1,10}([.,][0-9]{1,2})?")
        private val exchange = Regex("[0-9]{1,6}([.,][0-9]{1,6})?")
        private val limit = BigDecimal("10000000000")
        fun from(fx: FxPrice?, lira: BigDecimal?) = PriceDraft(
            fx?.currency ?: "TRY",
            (fx?.amount ?: lira)?.stripTrailingZeros()?.toPlainString()?.replace('.', ',').orEmpty(),
            fx?.rateText().orEmpty()
        )
    }

    fun parse(): FxPrice? {
        if (currency !in codes || !money.matches(amount.trim())) return null
        val value = amount.trim().replace(',', '.').toBigDecimal()
        val r = if (currency == "TRY") BigDecimal.ONE else {
            if (!exchange.matches(rate.trim())) return null
            rate.trim().replace(',', '.').toBigDecimal()
        }
        if (r.signum() <= 0) return null
        val price = FxPrice(currency, value, r)
        return price.takeIf { it.lira() < limit && (value.signum() == 0 || it.lira().signum() > 0) }
    }
}
