package com.farmshift.backendFarmShift.unit.finance;

import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceItemRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseTagRequest;
import com.farmshift.backendFarmShift.entity.InventoryItem;
import com.farmshift.backendFarmShift.entity.MeasurementUnit;
import com.farmshift.backendFarmShift.entity.ProductCategory;
import com.farmshift.backendFarmShift.entity.PurchaseInvoice;
import com.farmshift.backendFarmShift.entity.PurchaseTag;
import com.farmshift.backendFarmShift.entity.Supplier;
import com.farmshift.backendFarmShift.entity.WarehouseCategory;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.PurchaseService;
import com.farmshift.backendFarmShift.service.PurchaseTagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PurchaseBusinessRulesUnitTest {
    private final PurchaseInvoiceRepository invoices = mock(PurchaseInvoiceRepository.class);
    private final SupplierRepository suppliers = mock(SupplierRepository.class);
    private final PurchaseTagRepository tags = mock(PurchaseTagRepository.class);
    private final PurchasePaymentRepository payments = mock(PurchasePaymentRepository.class);
    private final ProductCategoryRepository products = mock(ProductCategoryRepository.class);
    private final InventoryItemRepository inventory = mock(InventoryItemRepository.class);
    private final WarehouseCategoryRepository warehouses = mock(WarehouseCategoryRepository.class);
    private final MeasurementUnitRepository units = mock(MeasurementUnitRepository.class);
    private final PurchaseService purchases = new PurchaseService(invoices, suppliers, products, inventory,
            tags, mock(ProductTypeRepository.class), warehouses, units, payments);
    private final LocalDate date = LocalDate.of(2026, 11, 26);
    private final Supplier supplier = new Supplier();

    @BeforeEach
    void existingInvoice() {
        supplier.setId(4L);
        supplier.setName("CP - Chăn nuôi Việt Nam");
        when(suppliers.findById(4L)).thenReturn(Optional.of(supplier));
        when(invoices.saveAndFlush(any(PurchaseInvoice.class))).thenAnswer(call -> {
            PurchaseInvoice saved = call.getArgument(0);
            if (saved.getId() == null) saved.setId(2L);
            return saved;
        });
        var invoice = new PurchaseInvoice();
        invoice.setId(2L);
        invoice.setCode("NH000002");
        invoice.setSupplier(supplier);
        invoice.setInvoiceDate(date);
        invoice.setStockStatus("Chưa nhập kho");
        invoice.setPaymentStatus("Trả sau");
        when(invoices.findById(2L)).thenReturn(Optional.of(invoice));
    }

    @ParameterizedTest(name = "createPurchaseInvoice / {0} — calculates paid amount and supplier debt")
    @CsvSource(value = {"UTCID01,Trả sau,NA,0,2000", "UTCID07,Thanh toán một phần,500,500,1500"}, nullValues = "NA")
    void calculatesNewInvoice(String id, String status, Long amount, long expectedPaid, long expectedDebt) {
        var result = purchases.create(request(4L, status, amount, 0L));

        assertEquals(2000L, result.totalAmount());
        assertEquals(expectedPaid, result.paidAmount());
        assertEquals(expectedDebt, result.debtAmount());
        assertEquals("Chưa nhập kho", result.stockStatus());
        if (expectedPaid > 0) {
            verify(payments).save(argThat(payment -> payment.getAmount() == expectedPaid
                    && payment.getInvoice().getId().equals(result.id())));
        } else {
            verifyNoInteractions(payments);
        }
    }

    @Test
    @DisplayName("createPurchaseInvoice / UTCID02 — requires a supplier")
    void rejectsMissingSupplier() {
        assertThrows(BadRequestException.class, () -> purchases.create(request(null, "Trả sau", null, 0L)));
        verify(invoices, never()).saveAndFlush(any());
        verifyNoInteractions(payments);
    }

    @ParameterizedTest(name = "createPurchaseInvoice / {0} — rejects invalid totals before writing")
    @CsvSource(value = {"UTCID08,Thanh toán một phần,NA,0", "UTCID13,Trả sau,NA,2001",
            "UTCID15,Thanh toán một phần,2001,0"}, nullValues = "NA")
    void rejectsInvalidInvoiceAmount(String id, String status, Long paid, long discount) {
        var request = request(4L, status, paid, discount);

        assertThrows(BadRequestException.class, () -> purchases.create(request));

        verify(invoices, never()).saveAndFlush(any());
        verifyNoInteractions(payments);
    }

    @Test
    @DisplayName("createPurchaseInvoice / UTCID11 — records stock, full payment and tag")
    void createsFullyPaidStockReceipt() {
        var warehouse = new WarehouseCategory();
        warehouse.setId(1L);
        when(warehouses.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(warehouse));
        var product = new ProductCategory();
        product.setId(2L);
        product.setName("cám gà");
        when(products.findById(2L)).thenReturn(Optional.of(product));
        var unit = new MeasurementUnit();
        unit.setId(3L);
        unit.setName("Kg");
        when(units.findByNameKey("kg")).thenReturn(Optional.of(unit));
        var existingStock = new InventoryItem();
        existingStock.setWarehouse(warehouse);
        existingStock.setProduct(product);
        existingStock.setUnit(unit);
        existingStock.setStock(BigDecimal.TEN);
        when(inventory.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(1L, 2L))
                .thenReturn(List.of(existingStock));
        var tag = new PurchaseTag();
        tag.setId(5L);
        tag.setName("Con giống");
        when(tags.findAllById(List.of(5L))).thenReturn(List.of(tag));
        var item = new PurchaseInvoiceItemRequest(2L, "cám gà", 2d, "Kg", 1000L, null, 1L);
        var request = new PurchaseInvoiceRequest(4L, null, date, List.of(item), 200L, 50L, null,
                "Thanh toán hoàn tất", "Đã nhập kho", null, null, null, List.of(5L));

        var result = purchases.create(request);

        assertEquals(1850L, result.totalAmount());
        assertEquals(1850L, result.paidAmount());
        assertEquals(0L, result.debtAmount());
        assertEquals("Đã nhập kho", result.stockStatus());
        assertEquals(List.of(5L), result.tagIds());
        verify(payments).save(argThat(payment -> payment.getAmount() == 1850));
        verify(inventory).save(argThat((InventoryItem stock) -> stock.getWarehouse() == warehouse
                && stock.getProduct() == product && stock.getUnit() == unit
                && stock.getStock().compareTo(BigDecimal.valueOf(2)) == 0));
    }

    @ParameterizedTest(name = "updatePurchaseInvoice / {0} — recalculates allowed changes on an unpaid invoice")
    @CsvSource({"UTCID01,0,0,2000", "UTCID11,200,50,1850"})
    void recalculatesEditedInvoice(String id, long discount, long otherCost, long expected) {
        var tag = new PurchaseTag();
        tag.setId(5L);
        tag.setName("Con giống");
        when(tags.findById(5L)).thenReturn(Optional.of(tag));
        var tagIds = discount > 0 ? List.of(5L) : List.<Long>of();

        var result = purchases.update(2L, new PurchaseInvoiceEditRequest(4L, date, null, null,
                tagIds, List.of(item()), discount, otherCost));

        assertEquals(expected, result.totalAmount());
        assertEquals(expected, result.debtAmount());
        assertEquals(0L, result.paidAmount());
        assertEquals(tagIds, result.tagIds());
        assertEquals(1, result.items().size());
        verifyNoInteractions(payments);
    }

    @ParameterizedTest(name = "updatePurchaseInvoice / {0} — backend persists the edit and recalculates debt")
    @CsvSource({"UTCID09,,12345,0,2000", "UTCID13,,,2001,0", "UTCID16,hd@01,,0,2000"})
    void editsInvoiceUsingBackendRules(String id, String reference, String note, long discount, long total) {
        var request = new PurchaseInvoiceEditRequest(4L, date, reference, note,
                List.of(), List.of(item()), discount, 0L);

        var result = purchases.update(2L, request);

        assertEquals(reference, result.referenceCode());
        assertEquals(note, result.note());
        assertEquals(total, result.totalAmount());
        assertEquals(total, result.debtAmount());
        assertEquals(0L, result.paidAmount());
        verifyNoInteractions(payments);
    }

    @ParameterizedTest(name = "{0} / UTCID07 — rejects duplicate tag after name normalization")
    @CsvSource({"createPurchaseTag,false,CÁM GÀ THỊT,cám gà thịt",
            "updatePurchaseTag,true,THỨC ĂN CHĂN NUÔI,thức ăn chăn nuôi"})
    void rejectsDuplicateTag(String sheet, boolean update, String name, String key) {
        var service = new PurchaseTagService(tags);
        var existing = new PurchaseTag();
        existing.setId(2L);
        when(tags.findById(2L)).thenReturn(Optional.of(existing));
        when(tags.existsByNameKeyAndIdNot(key, update ? 2L : -1L)).thenReturn(true);
        var input = new PurchaseTagRequest(name, "#019788", null);

        var error = assertThrows(ConflictException.class,
                () -> { if (update) service.update(2L, input); else service.create(input); });

        assertEquals("PURCHASE_TAG_DUPLICATE", error.getErrorCode());
        verify(tags, never()).saveAndFlush(any());
    }

    private PurchaseInvoiceRequest request(Long supplierId, String payment, Long paid, long discount) {
        return new PurchaseInvoiceRequest(supplierId, null, date, List.of(item()), discount, 0L,
                paid, payment, "Chưa nhập kho", null, null, null, null);
    }

    private static PurchaseInvoiceItemRequest item() {
        return new PurchaseInvoiceItemRequest(null, "cám gà", 2d, "Kg", 1000L, null);
    }
}
