package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.InventoryItemRequest;
import com.farmshift.backendFarmShift.dto.response.InventoryItemResponse;
import com.farmshift.backendFarmShift.dto.response.InventoryReceiptResponse;
import com.farmshift.backendFarmShift.entity.InventoryItem;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;
import java.time.LocalDate;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class InventoryItemService {
    private final InventoryItemRepository repository;
    private final WarehouseCategoryRepository warehouses;
    private final ProductCategoryRepository products;
    private final BrandRepository brands;
    private final MeasurementUnitRepository units;
    private final PurchaseInvoiceItemRepository purchaseItems;
    private final InternalStockVoucherItemRepository transferItems;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.farmshift.backendFarmShift.service.ai.DynamicVietnameseSpeechNormalizer speechNormalizer;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private WorkAssignmentService workAssignmentService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BarnRepository barnRepository;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AccountRepository accountRepository;
    /** warehouseId null: mọi hàng hóa của mọi kho (dùng khi gắn hàng hóa vào chương trình nuôi). */
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public List<InventoryItemResponse> list(Long warehouseId) { return list(warehouseId, false, true); }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public List<InventoryItemResponse> list(Long warehouseId, boolean includeReceipts) { return list(warehouseId, includeReceipts, true); }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public List<InventoryItemResponse> list(Long warehouseId, boolean includeReceipts, boolean canSeeFinance) {
        return list(warehouseId, null, includeReceipts, canSeeFinance, null);
    }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public List<InventoryItemResponse> list(Long warehouseId, boolean includeReceipts, boolean canSeeFinance, String workerEmail) {
        return list(warehouseId, null, includeReceipts, canSeeFinance, workerEmail);
    }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public List<InventoryItemResponse> list(Long warehouseId, Long areaId, boolean includeReceipts, boolean canSeeFinance, String workerEmail) {
        boolean effectiveIncludeReceipts = canSeeFinance && includeReceipts;
        List<InventoryItem> items;
        if (warehouseId != null) {
            if (!warehouses.existsById(warehouseId)) throw new ResourceNotFoundException("Kho không tồn tại.");
            if (areaId != null) {
                boolean belongs = warehouses.findAllByArea_Id(areaId).stream().anyMatch(w -> w.getId().equals(warehouseId));
                items = belongs ? repository.findByWarehouse_Id(warehouseId, Sort.by("createdAt", "id")) : List.of();
            } else {
                items = repository.findByWarehouse_Id(warehouseId, Sort.by("createdAt", "id"));
            }
        } else if (areaId != null) {
            java.util.Set<Long> areaWarehouseIds = warehouses.findAllByArea_Id(areaId).stream()
                    .map(com.farmshift.backendFarmShift.entity.WarehouseCategory::getId)
                    .collect(java.util.stream.Collectors.toSet());
            items = areaWarehouseIds.isEmpty()
                    ? List.of()
                    : repository.findByWarehouse_IdIn(areaWarehouseIds, Sort.by("warehouse.name", "product.name"));
        } else {
            items = repository.findAllWithDetailsBy(Sort.by("warehouse.name", "product.name"));
        }
        items = items.stream().filter(item -> !item.isDeleted() || item.getStock().signum() > 0).toList();
        var totals = new java.util.HashMap<StockKey, BigDecimal[]>();
        if (canSeeFinance) for (InventoryItem item : items) {
            var total = totals.computeIfAbsent(stockKey(item), ignored -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            total[0] = total[0].add(item.getStock());
            total[1] = total[1].add(item.getStock().multiply(item.getPrice()));
        }
        var averagePrices = new java.util.HashMap<StockKey, BigDecimal>();
        totals.forEach((key, total) -> averagePrices.put(key, total[0].signum() > 0
                ? total[1].divide(total[0], 0, java.math.RoundingMode.HALF_UP) : BigDecimal.ZERO));
        var receipts = effectiveIncludeReceipts ? receiptHistory(items) : Map.<Long, List<InventoryReceiptResponse>>of();
        return items.stream().map(item -> response(item, receipts.getOrDefault(item.getId(), List.of()), canSeeFinance, averagePrices.get(stockKey(item)))).toList();
    }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public InventoryItemResponse get(Long id) { return get(id, true); }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public InventoryItemResponse get(Long id, boolean canSeeFinance) { return get(id, canSeeFinance, null); }
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.view')")
    public InventoryItemResponse get(Long id, boolean canSeeFinance, String workerEmail) {
        var item = find(id);
        var receipts = canSeeFinance ? receiptHistory(List.of(item)).get(item.getId()) : List.<InventoryReceiptResponse>of();
        return response(item, receipts, canSeeFinance, null);
    }

    /** Bulk-load documented incoming events, including all receipts merged into an older transfer lot. */
    private Map<Long, List<InventoryReceiptResponse>> receiptHistory(List<InventoryItem> items) {
        if (items.isEmpty()) return Map.of();
        var transfers = transferItems.findIncomingReceipts(items.stream().map(InventoryItem::getId).toList());
        var purchaseIds = new java.util.HashSet<Long>();
        for (var item : items) if (item.getPurchaseInvoiceItemId() != null) purchaseIds.add(item.getPurchaseInvoiceItemId());
        for (var line : transfers) if (line.getSourceInventoryItem() != null && line.getSourceInventoryItem().getPurchaseInvoiceItemId() != null)
            purchaseIds.add(line.getSourceInventoryItem().getPurchaseInvoiceItemId());
        var purchases = new HashMap<Long, com.farmshift.backendFarmShift.entity.PurchaseInvoiceItem>();
        if (!purchaseIds.isEmpty()) for (var row : purchaseItems.findByIdIn(purchaseIds)) purchases.put(row.getId(), row);
        var result = new HashMap<Long, List<InventoryReceiptResponse>>();
        for (var item : items) {
            var receipts = new ArrayList<InventoryReceiptResponse>();
            var purchase = purchases.get(item.getPurchaseInvoiceItemId());
            if (purchase != null) {
                var invoice = purchase.getInvoice();
                LocalDate date = invoice.getImportedDate() != null ? invoice.getImportedDate() : invoice.getInvoiceDate();
                receipts.add(new InventoryReceiptResponse(invoice.getId(), invoice.getCode(), date != null ? date : receiptDate(item),
                        purchase.getQuantity() != null ? BigDecimal.valueOf(purchase.getQuantity()) : item.getStock(),
                        purchase.getUnit() != null ? purchase.getUnit() : unitName(item),
                        purchase.getUnitPrice() != null ? BigDecimal.valueOf(purchase.getUnitPrice()) : item.getPrice(),
                        "PURCHASE", null, null, null));
            }
            result.put(item.getId(), receipts);
        }
        for (var line : transfers) {
            var source = line.getSourceInventoryItem();
            var originalPurchase = source == null ? null : purchases.get(source.getPurchaseInvoiceItemId());
            var invoice = originalPurchase == null ? null : originalPurchase.getInvoice();
            var voucher = line.getVoucher();
            BigDecimal price = line.getUnitPrice();
            if (price == null || price.signum() == 0) {
                price = source != null && source.getPrice() != null && source.getPrice().signum() > 0 ? source.getPrice()
                        : originalPurchase != null && originalPurchase.getUnitPrice() != null ? BigDecimal.valueOf(originalPurchase.getUnitPrice()) : BigDecimal.ZERO;
            }
            result.get(line.getTargetInventoryItem().getId()).add(new InventoryReceiptResponse(
                    invoice == null ? null : invoice.getId(), invoice == null ? null : invoice.getCode(),
                    voucher.getMovementDate(), line.getQuantity(), line.getUnit() == null ? null : line.getUnit().getName(), price,
                    "TRANSFER", voucher.getId(), voucher.getCode(), source == null ? null : source.getId()));
        }
        for (var item : items) {
            var receipts = result.get(item.getId());
            if (receipts.isEmpty()) receipts.add(new InventoryReceiptResponse(null, null, receiptDate(item), item.getStock(),
                    unitName(item), item.getPrice(), "SNAPSHOT", null, null, null));
            // Legacy transfer lines sometimes lack a unit; use this lot's package specification.
            result.put(item.getId(), receipts.stream().map(receipt -> receipt.unit() != null && !receipt.unit().isBlank() ? receipt
                    : new InventoryReceiptResponse(receipt.invoiceId(), receipt.invoiceCode(), receipt.importedDate(), receipt.quantity(),
                    unitName(item), receipt.price(), receipt.sourceType(), receipt.voucherId(), receipt.voucherCode(), receipt.sourceInventoryItemId())).toList());
        }
        return result;
    }

    private static String unitName(InventoryItem item) {
        return item.getUnit() == null ? "đơn vị" : item.getUnit().getName();
    }

    private static LocalDate receiptDate(InventoryItem item) {
        return item.getCreatedAt() == null ? LocalDate.now(CycleService.VN_ZONE) : item.getCreatedAt().toLocalDate();
    }

    /** Recover a documented cost for old zero-price lots, without rewriting the source receipt. */
    public BigDecimal transferUnitPrice(InventoryItem item) {
        if (item.getPrice() != null && item.getPrice().signum() > 0) return item.getPrice();
        return receiptHistory(List.of(item)).get(item.getId()).stream().map(InventoryReceiptResponse::price)
                .filter(price -> price != null && price.signum() > 0).findFirst().orElse(BigDecimal.ZERO);
    }

    public java.util.Set<Long> allowedAreaIdsForWorker(String workerEmail) {
        if (workerEmail == null || workerEmail.isBlank() || workAssignmentService == null || barnRepository == null) {
            return java.util.Set.of();
        }
        java.util.Set<Long> barnIds = workAssignmentService.barnIdsOf(workerEmail);
        if (barnIds.isEmpty()) {
            return java.util.Set.of();
        }
        return barnRepository.findAllById(barnIds).stream()
                .map(com.farmshift.backendFarmShift.entity.Barn::getArea)
                .filter(java.util.Objects::nonNull)
                .map(com.farmshift.backendFarmShift.entity.FarmArea::getId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
    }

    public java.util.Set<Long> allowedWarehouseIdsForWorker(String workerEmail) {
        if (workerEmail == null || workerEmail.isBlank()) {
            return java.util.Set.of();
        }
        java.util.Set<Long> allowed = new java.util.HashSet<>();
        java.util.Set<Long> areaIds = allowedAreaIdsForWorker(workerEmail);
        if (!areaIds.isEmpty()) {
            warehouses.findAllByAreaIdIn(areaIds).forEach(w -> allowed.add(w.getId()));
        }
        if (accountRepository != null) {
            String normalizedEmail = workerEmail.strip().toLowerCase(java.util.Locale.ROOT);
            accountRepository.findByEmail(normalizedEmail)
                    .filter(a -> !Boolean.FALSE.equals(a.getIsActive()))
                    .map(com.farmshift.backendFarmShift.entity.Account::getId)
                    .ifPresent(workerId -> warehouses.findDistinctByWorkers_IdIn(List.of(workerId))
                            .forEach(w -> allowed.add(w.getId())));
        }
        return allowed;
    }
    @Transactional @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.manage') and @permissionScope.warehouse(@rolePermissions.currentAuthentication(), #request.warehouseId())")
    public InventoryItemResponse create(InventoryItemRequest request) {
        var item = new InventoryItem(); item.setStock(BigDecimal.ZERO); return save(item, request);
    }
    @Transactional @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.manage') and @permissionScope.inventoryItem(@rolePermissions.currentAuthentication(), #id) and @permissionScope.warehouse(@rolePermissions.currentAuthentication(), #request.warehouseId())")
    public InventoryItemResponse update(Long id, InventoryItemRequest request) { return save(find(id), request); }
    @Transactional @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'inventory.manage') and @permissionScope.inventoryItem(@rolePermissions.currentAuthentication(), #id)")
    public void delete(Long id) {
        find(id);
        // Atomic condition also protects against a concurrent undo returning stock to this lot.
        if (repository.hideDepleted(id) == 0) {
            throw new ConflictException("Không thể xóa hàng hóa đang còn tồn kho.", "INVENTORY_IN_USE", null);
        }
        if (speechNormalizer != null) speechNormalizer.evictLexiconCache();
    }
    private InventoryItem find(Long id) {
        return repository.findWithDetailsById(id).filter(item -> !item.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hàng hóa."));
    }
    private record StockKey(Long warehouseId, Long productId, Long unitId) { }
    private static StockKey stockKey(InventoryItem item) {
        return new StockKey(item.getWarehouse().getId(), item.getProduct().getId(), item.getUnit() == null ? null : item.getUnit().getId());
    }
    private InventoryItemResponse save(InventoryItem item, InventoryItemRequest request) {
        warehouses.findAllForUpdate();
        var warehouse = warehouses.findByIdAndDeletedFalse(request.warehouseId()).orElseThrow(() -> new ResourceNotFoundException("Kho đã chọn không tồn tại."));
        String name = java.text.Normalizer.normalize(request.name().strip(), java.text.Normalizer.Form.NFC);
        String key = name.toLowerCase(java.util.Locale.ROOT);
        // Share the catalog product across warehouses; inventory is unique per warehouse/product.
        var product = products.findByNameKey(key).orElseGet(() -> {
            var created = new com.farmshift.backendFarmShift.entity.ProductCategory();
            created.setName(name); created.setNameKey(key); created.setWarehouse(warehouse);
            return products.saveAndFlush(created);
        });
        var unit = units.findById(request.unitId()).orElseThrow(() -> new ResourceNotFoundException("Đơn vị tính đã chọn không tồn tại."));
        if (item.getId() != null && item.getStock().signum() != 0 && (item.getUnit() == null || !item.getUnit().getId().equals(unit.getId()))) {
            throw new ConflictException("Không thể đổi đơn vị của hàng hóa đang còn tồn kho.", "INVENTORY_IN_USE", "unitId");
        }
        boolean identityChanged = item.getId() == null
                || !item.getWarehouse().getId().equals(warehouse.getId())
                || !item.getProduct().getId().equals(product.getId());
        if (identityChanged && repository.existsByWarehouse_IdAndProduct_IdAndIdNotAndDeletedFalse(warehouse.getId(), product.getId(), item.getId() == null ? -1L : item.getId())) throw duplicate();
        if (item.getId() != null && item.getStock().signum() != 0 && (!item.getWarehouse().getId().equals(warehouse.getId()) || !item.getProduct().getId().equals(product.getId()))) {
            throw new ConflictException("Không thể đổi kho hoặc tên hàng hóa đang còn tồn kho.", "INVENTORY_IN_USE", null);
        }
        String image = request.imageUrl() == null ? null : request.imageUrl().strip();
        if (image != null && !image.isEmpty() && !(image.startsWith("/img/") || image.startsWith("https://") || image.startsWith("http://"))) throw new BadRequestException("Đường dẫn ảnh không hợp lệ.");
        item.setWarehouse(warehouse); item.setProduct(product); item.setPrice(request.price()); item.setImageUrl(image == null || image.isEmpty() ? null : image);
        item.setUnit(unit);
        item.setBrand(request.brandId() == null ? null : brands.findById(request.brandId()).orElseThrow(() -> new ResourceNotFoundException("Nhãn hiệu đã chọn không tồn tại.")));
        try {
            InventoryItemResponse saved = response(repository.saveAndFlush(item));
            if (speechNormalizer != null) speechNormalizer.evictLexiconCache();
            return saved;
        }
        catch (DataIntegrityViolationException exception) { throw duplicate(); }
    }
    private ConflictException duplicate() { return new ConflictException("Hàng hóa này đã có trong kho.", "INVENTORY_DUPLICATE", "productId"); }
    private InventoryItemResponse response(InventoryItem item) { return response(item, List.of(), true, null); }
    private InventoryItemResponse response(InventoryItem item, List<InventoryReceiptResponse> receipts,
                                           boolean canSeeFinance, BigDecimal averagePrice) {
        BigDecimal price = canSeeFinance ? item.getPrice() : null;
        return new InventoryItemResponse(item.getId(), item.getWarehouse().getId(), item.getWarehouse().getName(), item.getProduct().getId(), item.getProduct().getName(),
                item.getImageUrl(), price, item.getStock(), item.getBrand() == null ? null : item.getBrand().getId(), item.getBrand() == null ? "" : item.getBrand().getName(), item.getCreatedAt(),
                item.getUnit() == null ? null : item.getUnit().getId(), item.getUnit() == null ? "" : item.getUnit().getName(), item.getUnit() == null ? "" : item.getUnit().getCode(),
                item.getUnit() == null ? null : item.getUnit().getContentQuantity(), item.getUnit() == null ? null : item.getUnit().getContentUnit(),
                item.getProduct().getProductType(), receipts.isEmpty() ? null : receipts.getFirst(), canSeeFinance ? averagePrice : null, receipts);
    }
}
