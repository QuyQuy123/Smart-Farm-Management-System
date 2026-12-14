package com.farmshift.backendFarmShift.unit.inventory;

import com.farmshift.backendFarmShift.dto.request.InternalStockVoucherItemRequest;
import com.farmshift.backendFarmShift.dto.request.InternalStockVoucherRequest;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.InternalStockCodeGenerator;
import com.farmshift.backendFarmShift.service.InternalStockService;
import com.farmshift.backendFarmShift.service.InventoryItemService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalStockVoucherBusinessUnitTest {
    private final InternalStockVoucherRepository vouchers = mock(InternalStockVoucherRepository.class);
    private final WarehouseCategoryRepository warehouses = mock(WarehouseCategoryRepository.class);
    private final InternalStockCategoryRepository categories = mock(InternalStockCategoryRepository.class);
    private final ProductCategoryRepository products = mock(ProductCategoryRepository.class);
    private final InventoryItemRepository stock = mock(InventoryItemRepository.class);
    private final InternalStockCodeGenerator codes = mock(InternalStockCodeGenerator.class);
    private final InventoryItemService inventoryItems = mock(InventoryItemService.class);
    private final InternalStockService service = new InternalStockService(vouchers, categories, warehouses, products,
            mock(MeasurementUnitRepository.class), stock, mock(FarmingCycleRepository.class),
            mock(CycleExpenseRepository.class), codes, inventoryItems);
    private final ProductCategory product = new ProductCategory();

    @BeforeEach
    void prepareStock() {
        product.setId(10L);
        product.setName("Cám CP 551");
        when(products.findById(10L)).thenReturn(Optional.of(product));
        when(codes.nextCode()).thenReturn("XN000001");
        when(vouchers.save(any(InternalStockVoucher.class))).thenAnswer(call -> call.getArgument(0));
        when(stock.save(any(InventoryItem.class))).thenAnswer(call -> call.getArgument(0));
        warehouse(1L, "Kho cám gà Mía");
        warehouse(2L, "Kho cám Dabaco");
        warehouse(3L, "Kho thuốc");
    }

    @Nested
    @DisplayName("createInternalStockVoucher")
    class CreateInternalStockVoucher {
        @Test
        @DisplayName("createInternalStockVoucher / UTCID01 — records an export and deducts stock")
        void recordsExport() {
            assertCreatesVoucher("EXPORT", 1L);
        }

        @Test
        @DisplayName("createInternalStockVoucher / UTCID02 — rejects an export above available stock")
        void rejectsExportAboveStock() {
            assertRejectsOverdraw("EXPORT", 1L, 1000);
        }
    }

    @Nested
    @DisplayName("createInternalTransferCategory")
    class CreateInternalTransferCategory {
        @ParameterizedTest(name = "createInternalTransferCategory / {0} — moves stock between warehouses")
        @CsvSource({"UTCID01,1", "UTCID02,3"})
        void recordsTransfer(String id, long source) {
            assertCreatesVoucher("TRANSFER", source);
        }

        @Test
        @DisplayName("createInternalTransferCategory / UTCID04 — rejects a transfer above available stock")
        void rejectsTransferAboveStock() {
            assertRejectsOverdraw("TRANSFER", 3L, 111);
        }

        @Test
        @DisplayName("createInternalTransferCategory / UTCID03 — source and destination must differ")
        void rejectsSameWarehouse() {
            category("TRANSFER");

            var error = assertThrows(BadRequestException.class,
                    () -> service.create(request("TRANSFER", 1L, 1L, 1), "owner"));

            assertTrue(error.getMessage().contains("phải khác nhau"));
            verifyNoInteractions(stock, vouchers);
        }
    }

    private void assertCreatesVoucher(String type, long source) {
        stockLot(source);
        category(type);
        when(stock.takeStock(12L, new BigDecimal("1.000"))).thenReturn(1);

        var result = service.create(request(type, source, "TRANSFER".equals(type) ? 2L : null, 1), "owner");

        assertEquals("COMPLETED", result.status());
        assertEquals(type, result.movementType());
        assertEquals(source, result.sourceWarehouseId());
        assertEquals(new BigDecimal("15000.00"), result.totalAmount());
        assertEquals(new BigDecimal("1.000"), result.items().getFirst().quantity());
        verify(stock).takeStock(12L, new BigDecimal("1.000"));
        if ("TRANSFER".equals(type)) {
            assertEquals(2L, result.targetWarehouseId());
            verify(stock).save(argThat(lot -> lot.getWarehouse().getId().equals(2L)
                    && lot.getStock().compareTo(BigDecimal.ONE) == 0));
        }
        verify(vouchers).save(any(InternalStockVoucher.class));
    }

    private void assertRejectsOverdraw(String type, long source, int quantity) {
        stockLot(source);
        category(type);
        var error = assertThrows(BadRequestException.class, () -> service.create(
                request(type, source, "TRANSFER".equals(type) ? 2L : null, quantity), "owner"));

        assertTrue(error.getMessage().contains("MSG27"));
        verify(stock).takeStock(12L, BigDecimal.valueOf(quantity).setScale(3));
        verify(stock, never()).save(any());
        verifyNoInteractions(vouchers);
    }

    private void category(String type) {
        var category = new InternalStockCategory();
        category.setId(4L);
        category.setMovementType(type);
        category.setName("Lý do kiểm thử");
        when(categories.findById(4L)).thenReturn(Optional.of(category));
    }

    private void warehouse(long id, String name) {
        var warehouse = new WarehouseCategory();
        warehouse.setId(id);
        warehouse.setName(name);
        when(warehouses.findByIdAndDeletedFalse(id)).thenReturn(Optional.of(warehouse));
    }

    private void stockLot(long warehouseId) {
        var lot = new InventoryItem();
        lot.setId(12L);
        lot.setWarehouse(warehouses.findByIdAndDeletedFalse(warehouseId).orElseThrow());
        lot.setProduct(product);
        lot.setStock(BigDecimal.TEN);
        lot.setPrice(BigDecimal.valueOf(15000));
        when(inventoryItems.transferUnitPrice(lot)).thenReturn(lot.getPrice());
        when(stock.findById(12L)).thenReturn(Optional.of(lot));
    }

    private static InternalStockVoucherRequest request(String type, long source, Long target, int quantity) {
        return new InternalStockVoucherRequest(type, 4L, source, target, null,
                LocalDate.of(2026, 11, 27), null, null,
                List.of(new InternalStockVoucherItemRequest(10L, 12L, null, BigDecimal.valueOf(quantity), null, null)));
    }
}
