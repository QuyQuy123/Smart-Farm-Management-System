package com.farmshift.backendFarmShift.unit.inventory;

import com.farmshift.backendFarmShift.dto.request.*;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogBusinessRulesUnitTest {
    @ParameterizedTest(name = "{0} / UTCID03 — identical warehouse name already exists")
    @CsvSource({"createWarehouseCategory,false", "updateWarehouseCategory,true"})
    void rejectsDuplicateWarehouse(String sheet, boolean update) {
        var warehouses = mock(WarehouseCategoryRepository.class);
        var service = new WarehouseCategoryService(warehouses, mock(InventoryItemRepository.class),
                mock(ProductCategoryRepository.class), mock(InternalStockVoucherRepository.class));
        var current = new WarehouseCategory();
        current.setId(2L);
        var request = new WarehouseCategoryRequest("Kho thuốc & Vắc-xin", null);
        when(warehouses.findById(2L)).thenReturn(Optional.of(current));
        when(warehouses.existsByNameKey("kho thuốc & vắc-xin")).thenReturn(true);
        when(warehouses.existsByNameKeyAndIdNot("kho thuốc & vắc-xin", 2L)).thenReturn(true);

        var error = assertThrows(ConflictException.class,
                () -> { if (update) service.update(2L, request); else service.create(request); });

        assertEquals("WAREHOUSE_CATEGORY_DUPLICATE", error.getErrorCode());
        verify(warehouses, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / UTCID03 — identical product type already exists")
    @CsvSource({"createProductType,false", "updateProductType,true"})
    void rejectsDuplicateProductType(String sheet, boolean update) {
        var types = mock(ProductTypeRepository.class);
        var service = new ProductTypeService(types, mock(SupplierRepository.class));
        var current = new ProductType();
        current.setId(2L);
        var request = new ProductTypeRequest("Thuốc thú y", "Thuốc trị bệnh", 0);
        when(types.findById(2L)).thenReturn(Optional.of(current));
        when(types.existsByNameKey("thuốc thú y")).thenReturn(true);
        when(types.existsByNameKeyAndIdNot("thuốc thú y", 2L)).thenReturn(true);

        var error = assertThrows(ConflictException.class,
                () -> { if (update) service.update(2L, request); else service.create(request); });

        assertEquals("PRODUCT_TYPE_DUPLICATE", error.getErrorCode());
        verify(types, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / UTCID02 — supplier already exists in this group")
    @CsvSource({"createSupplier,false", "updateSupplier,true"})
    void rejectsDuplicateSupplier(String sheet, boolean update) {
        var suppliers = mock(SupplierRepository.class);
        var types = mock(ProductTypeRepository.class);
        var service = new SupplierService(suppliers, types, mock(PurchaseTagRepository.class),
                mock(PurchaseInvoiceRepository.class), mock(FlockRepository.class));
        var current = new Supplier();
        current.setId(2L);
        var type = new ProductType();
        type.setId(3L);
        var request = new SupplierRequest("Tập đoàn Dabaco Việt Nam", "Phạm Đức T", "0788251925", 3L);
        when(suppliers.findById(2L)).thenReturn(Optional.of(current));
        when(types.findById(3L)).thenReturn(Optional.of(type));
        when(suppliers.existsByNameKeyAndIdNot(eq(SupplierService.nameKey(request.name(), 3L)),
                eq(update ? 2L : -1L))).thenReturn(true);

        var error = assertThrows(ConflictException.class,
                () -> { if (update) service.update(2L, request); else service.create(request); });

        assertEquals("SUPPLIER_DUPLICATE", error.getErrorCode());
        verify(suppliers, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / {1} — requires both quantity and content unit")
    @CsvSource({"createMeasurementUnit,UTCID10,false,false", "createMeasurementUnit,UTCID12,false,true",
            "updateMeasurementUnit,UTCID10,true,false", "updateMeasurementUnit,UTCID12,true,true"})
    void requiresBothPartsOfMeasurement(String sheet, String id, boolean update, boolean quantityOnly) {
        var units = mock(MeasurementUnitRepository.class);
        var service = new MeasurementUnitService(units, mock(ProductCategoryRepository.class),
                mock(InventoryItemRepository.class));
        var current = new MeasurementUnit();
        current.setId(2L);
        when(units.findById(2L)).thenReturn(Optional.of(current));
        var request = new MeasurementUnitRequest("Kg", "Kilogram", "Kilogram tiêu chuẩn",
                quantityOnly ? BigDecimal.ONE : null, quantityOnly ? null : UsageUnit.KG);

        var error = assertThrows(BadRequestException.class,
                () -> { if (update) service.update(2L, request); else service.create(request); });

        assertEquals("UNIT_CONTENT_INCOMPLETE", error.getErrorCode());
        verify(units, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / UTCID05 — allows a contact with the same phone number")
    @CsvSource({"createCustomerContact,false", "updateCustomerContact,true"})
    void acceptsSharedContactNumber(String sheet, boolean update) {
        var contacts = mock(CustomerContactRepository.class);
        var service = new CustomerContactService(contacts);
        var current = new CustomerContact();
        current.setId(2L);
        when(contacts.findById(2L)).thenReturn(Optional.of(current));
        when(contacts.saveAndFlush(any(CustomerContact.class))).thenAnswer(call -> {
            CustomerContact saved = call.getArgument(0);
            if (saved.getId() == null) saved.setId(3L);
            return saved;
        });
        var request = new CustomerContactRequest("Phạm Đức T", "0123456789");

        var result = update ? service.update(2L, request) : service.create(request);

        assertEquals(request.name(), result.name());
        assertEquals(request.phone(), result.phone());
        verify(contacts).saveAndFlush(any(CustomerContact.class));
    }

    @ParameterizedTest(name = "addNewReason / {0} — reason names are unique across types")
    @CsvSource({"UTCID07,EXPORT,Xuất hủy", "UTCID08,EXPORT,XUẤT HỦY", "UTCID09,TRANSFER,Xuất hủy"})
    void rejectsDuplicateStockReason(String id, String type, String name) {
        var categories = mock(InternalStockCategoryRepository.class);
        var service = new InternalStockCategoryService(categories, mock(InternalStockVoucherRepository.class));
        when(categories.existsByNameKey("xuất hủy")).thenReturn(true);

        var error = assertThrows(ConflictException.class,
                () -> service.create(new InternalStockCategoryRequest(type, name, null)));

        assertEquals("INTERNAL_STOCK_CATEGORY_DUPLICATE", error.getErrorCode());
        verify(categories, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / UTCID02 — product already stocked in the selected warehouse")
    @CsvSource({"createInventoryItem,false", "updateInventoryItem,true"})
    void rejectsDuplicateInventoryItem(String sheet, boolean update) {
        var stock = mock(InventoryItemRepository.class);
        var warehouses = mock(WarehouseCategoryRepository.class);
        var products = mock(ProductCategoryRepository.class);
        var units = mock(MeasurementUnitRepository.class);
        var service = new InventoryItemService(stock, warehouses, products,
                mock(BrandRepository.class), units, mock(FarmingProgramStepRepository.class),
                mock(DailyTaskLogRepository.class), mock(PurchaseInvoiceItemRepository.class));
        var warehouse = new WarehouseCategory();
        warehouse.setId(1L);
        var product = new ProductCategory();
        product.setId(2L);
        var oldProduct = new ProductCategory();
        oldProduct.setId(3L);
        var unit = new MeasurementUnit();
        unit.setId(4L);
        var existing = new InventoryItem();
        existing.setId(5L);
        existing.setWarehouse(warehouse);
        existing.setProduct(oldProduct);
        existing.setUnit(unit);
        existing.setStock(BigDecimal.ZERO);
        when(warehouses.findById(1L)).thenReturn(Optional.of(warehouse));
        when(products.findByNameKey("cám gà thịt")).thenReturn(Optional.of(product));
        when(units.findById(4L)).thenReturn(Optional.of(unit));
        when(stock.findWithDetailsById(5L)).thenReturn(Optional.of(existing));
        when(stock.existsByWarehouse_IdAndProduct_IdAndIdNot(1L, 2L, update ? 5L : -1L)).thenReturn(true);
        var request = new InventoryItemRequest(1L, "Cám gà thịt", 4L, BigDecimal.valueOf(450000), null, null);

        var error = assertThrows(ConflictException.class,
                () -> { if (update) service.update(5L, request); else service.create(request); });

        assertEquals("INVENTORY_DUPLICATE", error.getErrorCode());
        verify(stock, never()).saveAndFlush(any());
    }
}
