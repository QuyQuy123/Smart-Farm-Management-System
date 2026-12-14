package com.farmshift.backendFarmShift.unit.finance;

import com.farmshift.backendFarmShift.dto.request.SalesOrderRequest;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.SalesInvoiceCodeService;
import com.farmshift.backendFarmShift.service.SalesOrderService;
import com.farmshift.backendFarmShift.service.ocr.WeightSlipStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalesOrderBusinessRulesUnitTest {
    private final SalesOrderRepository orders = mock(SalesOrderRepository.class);
    private final CustomerContactRepository buyers = mock(CustomerContactRepository.class);
    private final SalesInvoiceCodeService codes = mock(SalesInvoiceCodeService.class);
    private final WeightSlipStorage files = mock(WeightSlipStorage.class);
    private final FarmingCycleRepository cycles = mock(FarmingCycleRepository.class);
    private final BarnRepository barns = mock(BarnRepository.class);
    private final FlockRepository flocks = mock(FlockRepository.class);
    private final FlockMovementRepository movements = mock(FlockMovementRepository.class);
    private final SalesOrderService sales = new SalesOrderService(orders, buyers, codes, files, cycles, barns, flocks, movements);
    private final String orderId = "BH-QA";
    private final LocalDate date = LocalDate.of(2026, 11, 26);

    @BeforeEach
    void existingUnpaidInvoice() {
        var invoice = new SalesOrder();
        invoice.setId(orderId);
        invoice.setCode("BH000001");
        invoice.setCustomer("Nguyễn Văn A");
        invoice.setPhone("0912345678");
        invoice.setTotalAmount(new BigDecimal("500000.00"));
        invoice.setPaidAmount(BigDecimal.ZERO);
        when(orders.findForUpdate(orderId)).thenReturn(Optional.of(invoice));
        when(orders.save(any(SalesOrder.class))).thenAnswer(call -> call.getArgument(0));
        when(codes.nextCode()).thenReturn("BH000001");
    }

    @ParameterizedTest(name = "{0} / {1} — reconciles revenue and debt for {2}")
    @CsvSource(value = {
        "createSalesOrder,UTCID01,PAID,Tiền mặt,NA,1000000,0,0",
        "createSalesOrder,UTCID11,PAID,Chuyển khoản,NA,1000000,0,0",
        "createSalesOrder,UTCID12,PAID,Tiền mặt / Chuyển khoản,NA,1000000,0,0",
        "createSalesOrder,UTCID13,DEBT,NA,NA,0,1000000,0",
        "createSalesOrder,UTCID14,PARTIAL,Tiền mặt,500000,500000,500000,0",
        "createSalesOrder,UTCID18,PAID,Tiền mặt,NA,1000000,0,1",
        "updateSalesOrder,UTCID01,PAID,Tiền mặt,NA,1000000,0,0",
        "updateSalesOrder,UTCID11,PAID,Chuyển khoản,NA,1000000,0,0",
        "updateSalesOrder,UTCID12,PAID,Tiền mặt / Chuyển khoản,NA,1000000,0,0",
        "updateSalesOrder,UTCID13,DEBT,NA,NA,0,1000000,0",
        "updateSalesOrder,UTCID14,PARTIAL,Tiền mặt,500000,500000,500000,0",
        "updateSalesOrder,UTCID18,PAID,Tiền mặt,NA,1000000,0,1"
    }, nullValues = "NA")
    void calculatesSalesBalance(String sheet, String id, String status, String method, BigDecimal paid,
                                long expectedPaid, long expectedDebt, int dayOffset) {
        var request = request(orderId, date.plusDays(dayOffset), status, method, paid, null);

        var result = save(sheet, request);

        assertEquals(new BigDecimal("1000000.00"), result.getTotalAmount());
        assertEquals(0, result.getPaidAmount().compareTo(BigDecimal.valueOf(expectedPaid)));
        assertEquals(0, result.getBuyer().getDebt().compareTo(BigDecimal.valueOf(expectedDebt)));
        assertEquals(status, result.getStatus());
        assertEquals(method, result.getPaymentMethod());
        assertEquals(request.date(), result.getDate());
        verify(orders).save(result);
    }

    @ParameterizedTest(name = "{0} / {1} — rejects incomplete or excessive partial payment")
    @CsvSource(value = {
        "createSalesOrder,UTCID15,1000000", "createSalesOrder,UTCID16,1000001", "createSalesOrder,UTCID17,NA",
        "updateSalesOrder,UTCID15,1000000", "updateSalesOrder,UTCID16,1000001", "updateSalesOrder,UTCID17,NA"
    }, nullValues = "NA")
    void rejectsInvalidPartialPayment(String sheet, String id, BigDecimal paid) {
        var request = request(orderId, date, "PARTIAL", "Tiền mặt", paid, null);

        assertThrows(BadRequestException.class, () -> save(sheet, request));

        verify(orders, never()).save(any());
        verifyNoInteractions(buyers, movements);
    }

    @Test
    @DisplayName("createSalesOrder / UTCID19 — checks duplicate ID when attaching a weighing slip")
    void refusesDuplicateNewInvoiceWithSlip() {
        var previous = orders.findForUpdate(orderId).orElseThrow();
        when(orders.findById(orderId)).thenReturn(Optional.of(previous));

        var error = assertThrows(BadRequestException.class,
                () -> sales.createWithWeightSlip(request(orderId, date, "PAID", "Tiền mặt", null, null), null));

        assertTrue(error.getMessage().contains("đã tồn tại"));
        verifyNoInteractions(files, buyers);
        verify(orders, never()).save(any());
    }

    @Test
    @DisplayName("createSalesOrder / UTCID20 — rejects selling 10 birds from a flock of 5")
    void refusesSaleAboveRemainingFlock() {
        var barn = new Barn();
        barn.setId(3L);
        barn.setCurrentQuantity(5);
        var cycle = new FarmingCycle();
        cycle.setId(2L);
        cycle.setBarn(barn);
        var flock = new Flock();
        flock.setId(5L);
        flock.setCycle(cycle);
        flock.setStatus(FlockStatus.ACTIVE);
        flock.setQuantity(5);
        when(cycles.findById(2L)).thenReturn(Optional.of(cycle));
        when(barns.findByIdForUpdate(3L)).thenReturn(Optional.of(barn));
        when(flocks.findAllByCycleIdForUpdate(2L)).thenReturn(List.of(flock));

        var error = assertThrows(BadRequestException.class,
                () -> sales.create(request(orderId, date, "PAID", "Tiền mặt", null, 2L)));

        assertEquals("MSG27", error.getErrorCode());
        assertTrue(error.getMessage().contains("vượt quá số lượng tồn"));
        assertEquals(5, flock.getQuantity());
        assertEquals(5, barn.getCurrentQuantity());
        verifyNoInteractions(movements);
        verify(orders, never()).save(any());
    }

    @Test
    @DisplayName("updateSalesOrder / UTCID19 — identifier in the body must match the URL")
    void rejectsIdentifierMismatch() {
        assertThrows(BadRequestException.class,
                () -> sales.update(orderId, request("OTHER", date, "PAID", "Tiền mặt", null, null)));
        verifyNoInteractions(buyers);
    }

    @Test
    @DisplayName("updateSalesOrder / UTCID20 — existing invoice is required")
    void rejectsUnknownInvoice() {
        assertThrows(ResourceNotFoundException.class, () -> sales.update("UNKNOWN",
                request("UNKNOWN", date, "PAID", "Tiền mặt", null, null)));
        verifyNoInteractions(buyers);
    }

    @Test
    @DisplayName("updateSalesOrder / UTCID21 — rejects unsupported payment status")
    void rejectsUnknownStatus() {
        assertThrows(BadRequestException.class,
                () -> sales.update(orderId, request(orderId, date, "UNKNOWN", null, null, null)));
        verifyNoInteractions(buyers);
    }

    @ParameterizedTest(name = "{0} / {1} — a storage error must not produce a successful result")
    @CsvSource({"createSalesOrder,UTCID21", "updateSalesOrder,UTCID23"})
    void propagatesStorageFailure(String sheet, String id) {
        var storageError = new DataIntegrityViolationException("Failed to store test invoice");
        when(orders.save(any(SalesOrder.class))).thenThrow(storageError);

        var error = assertThrows(DataIntegrityViolationException.class,
                () -> save(sheet, request(orderId, date, "PAID", "Tiền mặt", null, null)));

        assertSame(storageError, error);
        verify(orders).save(any(SalesOrder.class));
    }

    private SalesOrder save(String sheet, SalesOrderRequest request) {
        return "updateSalesOrder".equals(sheet) ? sales.update(orderId, request) : sales.create(request);
    }

    private static SalesOrderRequest request(String id, LocalDate date, String status, String payment,
                                              BigDecimal paid, Long cycleId) {
        return new SalesOrderRequest(id, date, "Nguyễn Văn A", "0912345678", "Hà Nội",
                "Khu A - Chuồng A - L000002", 10, BigDecimal.valueOf(20), BigDecimal.valueOf(50000),
                status, paid, null, null, payment, cycleId);
    }
}
