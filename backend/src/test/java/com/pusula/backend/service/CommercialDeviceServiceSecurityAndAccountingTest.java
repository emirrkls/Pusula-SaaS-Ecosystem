package com.pusula.backend.service;

import com.pusula.backend.dto.SaleRequestDTO;
import com.pusula.backend.entity.*;
import com.pusula.backend.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommercialDeviceServiceSecurityAndAccountingTest {
    @Mock CommercialDeviceRepository deviceRepository;
    @Mock DeviceTypeRepository deviceTypeRepository;
    @Mock UserRepository userRepository;
    @Mock ServiceTicketRepository ticketRepository;
    @Mock CustomerRepository customerRepository;
    @Mock CurrentAccountRepository currentAccountRepository;
    @Mock ExpenseRepository expenseRepository;
    @Mock AuditLogService auditLogService;
    @Mock CurrentAccountLedgerService currentAccountLedgerService;

    private CommercialDeviceService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new CommercialDeviceService(deviceRepository, deviceTypeRepository, userRepository,
                ticketRepository, customerRepository, currentAccountRepository, expenseRepository, auditLogService,
                currentAccountLedgerService);
        admin = User.builder().id(1L).companyId(10L).username("admin").passwordHash("hash")
                .role("COMPANY_ADMIN").fullName("Admin").build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "password"));
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void priceOnlyUpdateLeavesStockAloneAndDoesNotExposePurchaseData() {
        var device = CommercialDevice.builder().id(5L).companyId(10L).quantity(7)
                .brand("Örnek").model("VRF").build();
        when(deviceRepository.findByIdAndCompanyIdForUpdate(5L,10L)).thenReturn(Optional.of(device));
        when(deviceRepository.save(device)).thenReturn(device);
        var buy = new FxPrice("USD", new BigDecimal("600"), new BigDecimal("39.125"));
        var sell = new FxPrice("EUR", new BigDecimal("870.50"), new BigDecimal("42.125"));
        var change = new CommercialDeviceService.PriceChange(buy, sell);
        var dto = service.updatePrices(5L,change);
        assertEquals(7, dto.getQuantity());
        assertEquals(new BigDecimal("23475.00"), dto.getBuyingPrice());
        assertEquals(new BigDecimal("36669.81"), dto.getSellingPrice());
        assertEquals("USD", dto.getBuyingFx().getCurrency());
        admin.setRole("TECHNICIAN");
        when(deviceRepository.findByIdAndCompanyId(5L,10L)).thenReturn(Optional.of(device));
        var limited = service.getById(5L);
        assertNull(limited.getBuyingFx()); assertNull(limited.getBuyingPrice());
        assertEquals("-", limited.getFormattedProfit());
        assertEquals("EUR", limited.getSellingFx().getCurrency());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.updatePrices(5L, change));
    }

    @Test
    void invalidPricingNeverRoundsToAFreeSaleOrSilentlyDropsCurrency() {
        assertThrows(IllegalArgumentException.class,
                () -> service.updatePrices(5L, new CommercialDeviceService.PriceChange(null, null)));
        verifyNoInteractions(deviceRepository);
        for (String rate : new String[]{"0","-3","0.0000001","1000000","0.000001"}) {
            assertThrows(IllegalArgumentException.class, () -> new FxPrice("USD",BigDecimal.ONE,new BigDecimal(rate)).toTry());
        }
        assertThrows(IllegalArgumentException.class, () -> new FxPrice("TRY",BigDecimal.ONE,BigDecimal.TEN).toTry());
        assertThrows(IllegalArgumentException.class, () -> new FxPrice("XXX",BigDecimal.ONE,BigDecimal.ONE).toTry());
        var previous = new FxPrice("GBP", BigDecimal.ONE, new BigDecimal("1.005"));
        assertEquals(new BigDecimal("1.01"),previous.toTry());
        assertThrows(IllegalArgumentException.class, () -> FxPrice.resolve(null,BigDecimal.ONE,previous));
        assertNull(FxPrice.resolve(new FxPrice("TRY",BigDecimal.ONE,BigDecimal.ONE),BigDecimal.ONE,previous));
    }

    @Test
    void lookupIsAlwaysScopedToAuthenticatedCompany() {
        when(deviceRepository.findByIdAndCompanyId(99L, 10L)).thenReturn(Optional.empty());
        assertNull(service.getById(99L));
        verify(deviceRepository, never()).findById(99L);
    }

    @Test
    void cardSaleRecordsFullRevenueAndSeparateCostWithoutCreatingCariDebt() {
        CommercialDevice device = CommercialDevice.builder().id(5L).companyId(10L)
                .brand("Test").model("VRF").quantity(2)
                .buyingPrice(new BigDecimal("400")).sellingPrice(new BigDecimal("500")).build();
        Customer customer = Customer.builder().id(20L).companyId(10L).name("Müşteri").build();
        when(deviceRepository.findByIdAndCompanyIdForUpdate(5L, 10L)).thenReturn(Optional.of(device));
        when(customerRepository.findByIdAndCompanyId(20L, 10L)).thenReturn(Optional.of(customer));
        when(ticketRepository.save(any(ServiceTicket.class))).thenAnswer(invocation -> {
            ServiceTicket ticket = invocation.getArgument(0);
            ticket.setId(30L);
            return ticket;
        });

        service.processSale(SaleRequestDTO.builder().deviceId(5L).customerId(20L)
                .sellingPrice(new BigDecimal("500")).paymentMethod("CREDIT_CARD")
                .saleDate(LocalDate.of(2026, 8, 12)).build());

        ArgumentCaptor<Expense> expenses = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository, times(2)).save(expenses.capture());
        Expense revenue = expenses.getAllValues().stream()
                .filter(row -> row.getCategory() == ExpenseCategory.DEVICE_SALE).findFirst().orElseThrow();
        Expense cost = expenses.getAllValues().stream()
                .filter(row -> row.getSourceType().equals("COMMERCIAL_DEVICE_COST")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("-500"), revenue.getAmount());
        assertEquals(new BigDecimal("400"), cost.getAmount());
        assertEquals(PaymentMethod.CREDIT_CARD, revenue.getPaymentMethod());
        assertEquals(1, device.getQuantity());
        verifyNoInteractions(currentAccountRepository);
    }
}
