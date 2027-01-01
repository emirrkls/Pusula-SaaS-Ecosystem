package com.pusula.desktop.controller;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.pusula.desktop.dto.CurrentAccountHistoryDTO;
import com.pusula.desktop.util.LocalDateTimeTypeAdapter;
import com.pusula.desktop.util.LocalDateTypeAdapter;
import com.pusula.desktop.util.SessionManager;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CustomerBalancePaneTest {
    private final Gson gson = new GsonBuilder()
            .registerTypeAdapter(LocalDate.class, new LocalDateTypeAdapter())
            .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeTypeAdapter())
            .create();

    @Test
    void separatesCollectionsFromDiscountsReversalsAndManualChanges() {
        var history = gson.fromJson("""
                {"accountId":1,"customerId":3,"currentBalance":99.50,"transactions":[
                    {"type":"CHARGE","amount":112.75},
                    {"type":"CHARGE","amount":50.00},
                    {"type":"PAYMENT","amount":-20.01},
                    {"type":"PAYMENT","amount":-10.99},
                    {"type":"DISCOUNT","amount":-3.25},
                    {"type":"REVERSAL","amount":-50.00},
                    {"type":"ADJUSTMENT","amount":25.00},
                    {"type":"ADJUSTMENT","amount":-4.00}
                ]}
                """, CurrentAccountHistoryDTO.class);
        var totals = CustomerBalancePane.Totals.from(history.getTransactions());
        assertEquals(new BigDecimal("162.75"), totals.charges());
        assertEquals(new BigDecimal("31.00"), totals.payments());
        assertEquals(new BigDecimal("3.25"), totals.discounts());
        assertEquals(new BigDecimal("50.00"), totals.reversals());
        assertEquals(new BigDecimal("21.00"), totals.adjustments());
        assertEquals(history.getCurrentBalance(), totals.charges().subtract(totals.payments())
                .subtract(totals.discounts()).subtract(totals.reversals()).add(totals.adjustments()));
    }

    @Test
    void noTransactionsMeansNoRecordedCollections() {
        var totals = CustomerBalancePane.Totals.from(List.of());
        assertEquals(BigDecimal.ZERO, totals.charges());
        assertEquals(BigDecimal.ZERO, totals.payments());
        assertEquals(BigDecimal.ZERO, totals.adjustments());
    }

    @Test
    void requiresBothAdministratorAndFinanceEntitlement() {
        var features = Map.of("FINANCE_MODULE", true);
        try {
            SessionManager.setSession("fixture", "Test", "TECHNICIAN", 1L, "Test", features);
            assertFalse(CustomerBalancePane.allowed());
            SessionManager.setSession("fixture", "Test", "COMPANY_ADMIN", 1L);
            assertFalse(CustomerBalancePane.allowed());
            SessionManager.setSession("fixture", "Test", "COMPANY_ADMIN", 1L, "Test", features);
            assertTrue(CustomerBalancePane.allowed());
            SessionManager.setSession("fixture", "Test", "SUPER_ADMIN", 1L, "Test", features);
            assertTrue(CustomerBalancePane.allowed());
        } finally {
            SessionManager.clearSession();
        }
    }
}
