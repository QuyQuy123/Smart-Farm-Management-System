package com.farmshift.backendFarmShift.service;

import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceItemRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceRequest;
import com.farmshift.backendFarmShift.dto.request.PurchasePaymentRequest;
import com.farmshift.backendFarmShift.dto.request.PurchaseStockImportRequest;
import com.farmshift.backendFarmShift.dto.response.PurchaseInvoiceItemResponse;
import com.farmshift.backendFarmShift.dto.response.PurchaseInvoiceResponse;
import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PurchaseService {
    /** Trạng thái "kho" của hóa đơn con giống: gà vào thẳng chuồng, không cộng tồn kho. */
    public static final String STOCK_TO_BARN = "Đã nhập chuồng";

    private final PurchaseInvoiceRepository invoiceRepository;
    private final SupplierRepository supplierRepository;
    private final ProductCategoryRepository productCategoryRepository;
    private final InventoryItemRepository inventoryRepository;
    private final PurchaseTagRepository tagRepository;
    private final ProductTypeRepository productTypeRepository;
    private final WarehouseCategoryRepository warehouseCategoryRepository;
    private final MeasurementUnitRepository measurementUnitRepository;
    private final PurchasePaymentRepository paymentRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.farmshift.backendFarmShift.service.ai.DynamicVietnameseSpeechNormalizer speechNormalizer;

    private long netLineAmount(PurchaseInvoiceItemRequest row) {
        long gross = BigDecimal.valueOf(row.qty()).multiply(BigDecimal.valueOf(row.price()))
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
        long discount = row.discountAmount() == null ? 0L : row.discountAmount();
        if (discount < 0 || discount > gross) {
            throw new BadRequestException("Chiết khấu dòng hàng phải không âm và không vượt quá thành tiền.");
        }
        return gross - discount;
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.view')")
    public List<PurchaseInvoiceResponse> list(String search, String paymentStatus) {
        return invoiceRepository.searchInvoices(search, paymentStatus).stream().map(this::toResponse).toList();
    }

    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.view')")
    public PurchaseInvoiceResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.edit')")
    public PurchaseInvoiceResponse update(Long id, com.farmshift.backendFarmShift.dto.request.PurchaseInvoiceEditRequest request) {
        warehouseCategoryRepository.findAllForUpdate();
        var invoice = findForUpdate(id);
        requireNotFlockInvoice(invoice);
        if ("Đã hủy".equals(invoice.getStockStatus()) || "Đã nhập kho".equalsIgnoreCase(invoice.getStockStatus())
                || invoice.getPaidAmount() > 0 || "Thanh toán hoàn tất".equalsIgnoreCase(invoice.getPaymentStatus()))
            throw new BadRequestException("Chỉ được sửa hóa đơn chưa thanh toán và chưa nhập kho.");
        if (!invoice.getSupplier().getId().equals(request.supplierId()))
            throw new BadRequestException("Không được thay đổi nhà cung cấp của hóa đơn.");
        long itemsTotal = 0;
        var updatedItems = new ArrayList<PurchaseInvoiceItem>();
        for (var row : request.items()) {
            if (!Double.isFinite(row.qty()) || row.qty() <= 0 || row.price() < 0 || row.name().strip().length() > 200 || row.unit().strip().length() > 50)
                throw new BadRequestException("Thông tin mặt hàng không hợp lệ.");
            long amount;
            try {
                amount = netLineAmount(row);
                itemsTotal = Math.addExact(itemsTotal, amount);
            } catch (ArithmeticException e) { throw new BadRequestException("Giá trị hóa đơn vượt giới hạn cho phép."); }
            var product = row.productCategoryId() == null ? null : productCategoryRepository.findById(row.productCategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Mặt hàng không tồn tại."));
            var updatedItem = new PurchaseInvoiceItem(invoice, product, row.name().strip(), row.qty(), row.unit().strip(), row.price(), row.vatRate(), amount);
            updatedItem.setDiscountAmount(row.discountAmount());
            updatedItem.setWarehouse(resolveItemWarehouse(product, row.warehouseId()));
            updatedItems.add(updatedItem);
        }
        long total;
        try { total = Math.max(0, Math.addExact(Math.subtractExact(itemsTotal, request.discountAmount()), request.otherCost())); }
        catch (ArithmeticException e) { throw new BadRequestException("Giá trị hóa đơn vượt giới hạn cho phép."); }
        invoice.getItems().clear();
        updatedItems.forEach(invoice::addItem);
        invoice.setDiscountAmount(request.discountAmount()); invoice.setOtherCost(request.otherCost()); invoice.setTotalAmount(total);
        invoice.setInvoiceDate(request.date());
        invoice.setReferenceCode(request.referenceCode() == null ? null : request.referenceCode().strip());
        invoice.setNote(request.note() == null ? null : request.note().strip());
        var tags = new HashSet<PurchaseTag>();
        if (request.tagIds() != null) for (Long tagId : request.tagIds()) tags.add(tagRepository.findById(tagId).orElseThrow(() -> new ResourceNotFoundException("Thẻ tag không tồn tại.")));
        invoice.setTags(tags);
        return toResponse(invoiceRepository.saveAndFlush(invoice));
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.cancel')")
    public void delete(Long id) {
        var invoice = findForUpdate(id);
        requireNotFlockInvoice(invoice);
        if ("Đã nhập kho".equalsIgnoreCase(invoice.getStockStatus()) || invoice.getPaidAmount() > 0)
            throw new BadRequestException("Không thể xóa hóa đơn đã nhập kho hoặc đã thanh toán.", "MSG39");
        invoiceRepository.delete(invoice);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.create')")
    public PurchaseInvoiceResponse create(PurchaseInvoiceRequest request) {
        warehouseCategoryRepository.findAllForUpdate();
        Supplier supplier = resolveSupplier(request);

        PurchaseInvoice invoice = new PurchaseInvoice();
        invoice.setCode(generateNextCode());
        invoice.setSupplier(supplier);
        invoice.setInvoiceDate(request.date());
        invoice.setDiscountAmount(request.discountAmount() != null ? request.discountAmount() : 0L);
        invoice.setOtherCost(request.otherCost() != null ? request.otherCost() : 0L);
        invoice.setReferenceCode(request.referenceCode() != null ? request.referenceCode().strip() : null);
        invoice.setNote(request.note() != null ? request.note().strip() : "");
        String attachment = trimOrNull(request.attachmentUrl());
        if (attachment != null && !(attachment.startsWith("/img/") || attachment.startsWith("https://") || attachment.startsWith("http://"))) {
            throw new BadRequestException("Đường dẫn ảnh chứng từ không hợp lệ.");
        }
        invoice.setAttachmentUrl(attachment);

        if (request.tagIds() != null && !request.tagIds().isEmpty()) {
            invoice.setTags(new HashSet<>(tagRepository.findAllById(request.tagIds())));
        }

        long itemsTotal = 0L;
        for (PurchaseInvoiceItemRequest itemReq : request.items()) {
            ProductCategory category = null;
            if (itemReq.productCategoryId() != null) {
                category = productCategoryRepository.findById(itemReq.productCategoryId()).orElseThrow(() -> new ResourceNotFoundException("Hàng hóa đã chọn không tồn tại."));
            }
            if (!Double.isFinite(itemReq.qty())) throw new BadRequestException("Số lượng không hợp lệ.");
            long lineAmount = netLineAmount(itemReq);
            itemsTotal = Math.addExact(itemsTotal, lineAmount);

            PurchaseInvoiceItem item = new PurchaseInvoiceItem(
                    invoice,
                    category,
                    category == null ? itemReq.name().strip() : category.getName(),
                    itemReq.qty(),
                    itemReq.unit().strip(),
                    itemReq.price(),
                    itemReq.vatRate(),
                    lineAmount
            );
            item.setDiscountAmount(itemReq.discountAmount());
            item.setWarehouse(resolveItemWarehouse(category, itemReq.warehouseId()));
            invoice.addItem(item);
        }

        if (invoice.getDiscountAmount() > itemsTotal) throw new BadRequestException("Chiết khấu không được vượt quá tiền hàng.");
        long totalAmount = Math.max(0L, itemsTotal - invoice.getDiscountAmount() + invoice.getOtherCost());
        invoice.setTotalAmount(totalAmount);

        long paid = request.paidAmount() != null ? request.paidAmount() : 0L;
        String paymentStatus = request.paymentStatus();

        if ("Thanh toán hoàn tất".equalsIgnoreCase(paymentStatus)) {
            paid = totalAmount;
            paymentStatus = "Thanh toán hoàn tất";
        } else if ("Trả sau".equalsIgnoreCase(paymentStatus)) {
            paid = 0L;
            paymentStatus = "Trả sau";
        } else if ("Thanh toán một phần".equalsIgnoreCase(paymentStatus) || paymentStatus == null || paymentStatus.isBlank()) {
            if (paid >= totalAmount && totalAmount > 0) {
                paymentStatus = "Thanh toán hoàn tất";
            } else if (paid > 0) {
                paymentStatus = "Thanh toán một phần";
            } else {
                paymentStatus = "Trả sau";
            }
        }
        if ("Thanh toán một phần".equalsIgnoreCase(request.paymentStatus()) && (request.paidAmount() == null || request.paidAmount() <= 0 || request.paidAmount() > totalAmount))
            throw new BadRequestException("Tiền trả trước phải lớn hơn 0 và không vượt quá tổng tiền.");
        invoice.setPaidAmount(paid);
        invoice.setPaymentStatus(paymentStatus);

        String stockStatus = request.stockStatus();
        if (stockStatus == null || stockStatus.isBlank()) {
            stockStatus = "Đã nhập kho";
        }
        invoice.setStockStatus(stockStatus);

        PurchaseInvoice saved = invoiceRepository.saveAndFlush(invoice);

        if (paid > 0) {
            String payNote = "Thanh toán khi tạo hóa đơn " + saved.getCode();
            recordPayment(saved, paid, saved.getInvoiceDate(), "Tiền mặt", payNote);
        }

        // If stock is marked as IMPORTED on creation, update inventory immediately
        if ("Đã nhập kho".equalsIgnoreCase(stockStatus)) {
            saved.setImportedDate(LocalDate.now(java.time.ZoneId.of("Asia/Bangkok")));
            increaseStockForInvoice(saved);
        }

        return toResponse(saved);
    }

    /**
     * Hóa đơn nhập con giống tự tạo khi nhập đàn mua ngoài: một dòng "con giống" = số con × giá con giống.
     * Gà vào thẳng chuồng nên không cộng tồn kho; số lượng / giá sửa ở đàn, không sửa trên hóa đơn.
     */
    @Transactional
    public PurchaseInvoice createForFlock(Flock flock, Supplier supplier, String paymentStatus) {
        long unitPrice;
        long total;
        try {
            unitPrice = flock.getUnitPrice().setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
            total = Math.multiplyExact(unitPrice, (long) flock.getImportQuantity());
        } catch (ArithmeticException e) { throw new BadRequestException("Giá trị hóa đơn vượt giới hạn cho phép."); }
        FarmingCycle cycle = flock.getCycle();
        PurchaseInvoice invoice = new PurchaseInvoice();
        invoice.setCode(generateNextCode());
        invoice.setSupplier(supplier);
        invoice.setInvoiceDate(flock.getImportDate());
        invoice.setFlock(flock);
        String breed = flock.getProgram() == null ? null : flock.getProgram().getBreed();
        String name = "Con giống " + (breed == null || breed.isBlank() ? flock.getName() : breed) + " (đàn " + CycleService.flockCode(flock) + ")";
        invoice.addItem(new PurchaseInvoiceItem(invoice, null, name.length() > 200 ? name.substring(0, 200) : name,
                (double) flock.getImportQuantity(), "Con", unitPrice, 0.0, total));
        invoice.setTotalAmount(total);
        boolean paid = "Thanh toán hoàn tất".equals(paymentStatus);
        invoice.setPaidAmount(paid ? total : 0L);
        invoice.setPaymentStatus(paid ? "Thanh toán hoàn tất" : "Trả sau");
        invoice.setStockStatus(STOCK_TO_BARN);
        invoice.setImportedDate(flock.getImportDate());
        invoice.setNote("Nhập đàn " + flock.getName() + " vào " + cycle.getBarn().getName() + " · lứa " + cycle.getCycleNumber());
        PurchaseInvoice saved = invoiceRepository.saveAndFlush(invoice);
        if (paid && total > 0) {
            String payNote = "Thanh toán nhập đàn " + flock.getName();
            recordPayment(saved, total, flock.getImportDate(), "Tiền mặt", payNote);
        }
        return saved;
    }

    /** Called only while correcting pristine flock imports, under the barn lock. */
    void requireCorrectableFlockInvoices(Long flockId) {
        for (PurchaseInvoice invoice : invoiceRepository.findAllForFlockForUpdate(flockId)) {
            if (invoice.getPaidAmount() > 0 || paymentRepository.existsByInvoice_Id(invoice.getId())
                    || (!STOCK_TO_BARN.equals(invoice.getStockStatus()) && !"Đã hủy".equals(invoice.getStockStatus()))) {
                throw new BadRequestException("Hóa đơn con giống đã phát sinh thanh toán hoặc nhập kho. Không thể sửa hoặc xóa đàn; vui lòng thực hiện điều chỉnh chứng từ.", "FLOCK_INVOICE_FINALIZED");
            }
        }
    }

    @Transactional
    public PurchaseInvoice syncCorrectedFlock(Flock flock, Supplier supplier, String paymentStatus) {
        requireCorrectableFlockInvoices(flock.getId());
        List<PurchaseInvoice> invoices = invoiceRepository.findAllForFlockForUpdate(flock.getId());
        if (supplier == null || flock.getUnitPrice().signum() == 0) {
            invoiceRepository.deleteAll(invoices);
            invoiceRepository.flush();
            return null;
        }
        PurchaseInvoice invoice = invoices.stream().filter(p -> !"Đã hủy".equals(p.getStockStatus())).findFirst().orElse(null);
        if (invoice == null) return createForFlock(flock, supplier, paymentStatus);
        if (invoices.stream().filter(p -> !"Đã hủy".equals(p.getStockStatus())).count() > 1) {
            throw new BadRequestException("Đàn có nhiều hóa đơn liên kết. Vui lòng kiểm tra chứng từ trước khi sửa.", "FLOCK_INVOICE_FINALIZED");
        }
        long price, total;
        try {
            price = flock.getUnitPrice().setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
            total = Math.multiplyExact(price, (long) flock.getImportQuantity());
        } catch (ArithmeticException e) { throw new BadRequestException("Giá trị hóa đơn vượt giới hạn cho phép."); }
        invoice.setSupplier(supplier);
        invoice.setInvoiceDate(flock.getImportDate());
        invoice.setImportedDate(flock.getImportDate());
        invoice.setTotalAmount(total);
        invoice.getItems().clear();
        String name = "Con giống " + flock.getName() + " (đàn " + CycleService.flockCode(flock) + ")";
        invoice.addItem(new PurchaseInvoiceItem(invoice, null, name.length() > 200 ? name.substring(0, 200) : name,
                (double) flock.getImportQuantity(), "Con", price, 0.0, total));
        invoice.setNote("Nhập đàn " + flock.getName() + " vào " + flock.getCycle().getBarn().getName() + " · lứa " + flock.getCycle().getCycleNumber());
        boolean paid = "Thanh toán hoàn tất".equals(paymentStatus);
        invoice.setPaidAmount(paid ? total : 0L);
        invoice.setPaymentStatus(paid ? "Thanh toán hoàn tất" : "Trả sau");
        PurchaseInvoice saved = invoiceRepository.saveAndFlush(invoice);
        if (paid) recordPayment(saved, total, flock.getImportDate(), "Tiền mặt", "Thanh toán nhập đàn " + flock.getName());
        return saved;
    }

    @Transactional
    public void deleteCorrectableFlockInvoices(Long flockId) {
        requireCorrectableFlockInvoices(flockId);
        invoiceRepository.deleteAll(invoiceRepository.findAllForFlockForUpdate(flockId));
        invoiceRepository.flush();
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.import')")
    public PurchaseInvoiceResponse importStock(Long id) {
        return importStock(id, null);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.import')")
    public PurchaseInvoiceResponse importStock(Long id, PurchaseStockImportRequest request) {
        warehouseCategoryRepository.findAllForUpdate();
        PurchaseInvoice invoice = findForUpdate(id);
        requireNotFlockInvoice(invoice);
        if ("Đã nhập kho".equalsIgnoreCase(invoice.getStockStatus())) {
            return toResponse(invoice);
        }
        if ("Đã hủy".equalsIgnoreCase(invoice.getStockStatus())) {
            throw new BadRequestException("Không thể nhập kho cho hóa đơn đã bị hủy.");
        }

        if (request != null) {
            var itemsById = new HashMap<Long, PurchaseInvoiceItem>();
            invoice.getItems().forEach(item -> itemsById.put(item.getId(), item));
            var seen = new HashSet<Long>();
            var warehouseIds = request.items().stream().map(row -> row.warehouseId()).filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
            var warehouses = new HashMap<Long, WarehouseCategory>();
            warehouseCategoryRepository.findAllById(warehouseIds).forEach(warehouse -> warehouses.put(warehouse.getId(), warehouse));
            for (var row : request.items()) {
                if (!itemsById.containsKey(row.itemId()) || !seen.add(row.itemId()))
                    throw new BadRequestException("Dòng hàng không thuộc hóa đơn hoặc bị trùng.");
                var warehouse = warehouses.get(row.warehouseId());
                if (row.warehouseId() != null && warehouse == null) throw new BadRequestException("Kho nhận hàng không tồn tại.");
            }
            for (var row : request.items()) {
                itemsById.get(row.itemId()).setWarehouse(warehouses.get(row.warehouseId()));
            }
        }
        requireItemWarehouses(invoice);
        invoice.setStockStatus("Đã nhập kho");
        invoice.setImportedDate(LocalDate.now(java.time.ZoneId.of("Asia/Bangkok")));
        increaseStockForInvoice(invoice);

        return toResponse(invoiceRepository.saveAndFlush(invoice));
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.pay')")
    public PurchaseInvoiceResponse pay(Long id, PurchasePaymentRequest request) {
        PurchaseInvoice invoice = findForUpdate(id);
        if ("Đã hủy".equalsIgnoreCase(invoice.getStockStatus())) {
            throw new BadRequestException("Không thể thanh toán cho hóa đơn đã bị hủy.");
        }

        long remaining = Math.max(0L, invoice.getTotalAmount() - invoice.getPaidAmount());
        if (request.amount() > remaining) {
            throw new BadRequestException("Số tiền thanh toán vượt quá công nợ còn lại (" + remaining + "đ).");
        }

        long newPaid = invoice.getPaidAmount() + request.amount();
        invoice.setPaidAmount(newPaid);

        if (newPaid >= invoice.getTotalAmount()) {
            invoice.setPaymentStatus("Thanh toán hoàn tất");
        } else {
            invoice.setPaymentStatus("Thanh toán một phần");
        }

        if (request.note() != null && !request.note().isBlank()) {
            String updatedNote = invoice.getNote() == null || invoice.getNote().isBlank()
                    ? request.note().strip()
                    : invoice.getNote() + " | " + request.note().strip();
            invoice.setNote(updatedNote);
        }

        PurchaseInvoice saved = invoiceRepository.saveAndFlush(invoice);
        LocalDate payDate = request.paymentDate() != null
                ? request.paymentDate()
                : LocalDate.now(java.time.ZoneId.of("Asia/Bangkok"));
        String method = request.paymentMethod() != null && !request.paymentMethod().isBlank()
                ? request.paymentMethod().strip()
                : "Tiền mặt";
        recordPayment(saved, request.amount(), payDate, method, request.note());

        return toResponse(saved);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("@rolePermissions.internalAllowed(@rolePermissions.currentAuthentication(), 'purchase.cancel')")
    public void cancel(Long id) {
        PurchaseInvoice invoice = findForUpdate(id);
        requireNotFlockInvoice(invoice);

        // System rule: finalized/stocked or paid records cannot be cancelled/deleted
        if ("Đã nhập kho".equalsIgnoreCase(invoice.getStockStatus()) || invoice.getPaidAmount() > 0) {
            throw new BadRequestException(
                    "Bản ghi đã quyết toán không thể bị xóa. Vui lòng sử dụng điều chỉnh hoặc đính chính được cấp quyền.",
                    "MSG39"
            );
        }

        invoice.setStockStatus("Đã hủy");
        invoiceRepository.saveAndFlush(invoice);
    }

    private WarehouseCategory resolveItemWarehouse(ProductCategory product, Long warehouseId) {
        if (warehouseId == null) return null;
        return warehouseCategoryRepository.findByIdAndDeletedFalse(warehouseId)
                .orElseThrow(() -> new BadRequestException("Kho nhận hàng không tồn tại."));
    }

    private void requireItemWarehouses(PurchaseInvoice invoice) {
        if (invoice.getItems().stream().anyMatch(item -> (item.getWarehouse() == null || item.getWarehouse().isDeleted()))) {
            var general = warehouseCategoryRepository.findByGeneralWarehouseTrue()
                    .orElseThrow(() -> new BadRequestException("Vui lòng thiết lập Kho tổng hoặc chọn kho nhận hàng trước khi nhập kho.", "MSG04"));
            invoice.getItems().stream().filter(item -> (item.getWarehouse() == null || item.getWarehouse().isDeleted())).forEach(item -> item.setWarehouse(general));
        }
    }

    private void increaseStockForInvoice(PurchaseInvoice invoice) {
        requireItemWarehouses(invoice);
        for (PurchaseInvoiceItem item : invoice.getItems()) {
            String name = Normalizer.normalize(item.getProductName().strip(), Normalizer.Form.NFC);
            String nameKey = name.toLowerCase(Locale.ROOT);

            ProductCategory product = item.getProductCategory();
            if (product == null) {
                product = productCategoryRepository.findByNameKey(nameKey).orElse(null);
            }

            WarehouseCategory warehouse = item.getWarehouse();

            if (product == null) {
                product = new ProductCategory();
                product.setName(name);
                product.setNameKey(nameKey);
                product.setWarehouse(warehouse);
                product = productCategoryRepository.saveAndFlush(product);
            }

            MeasurementUnit unit = null;
            if (item.getUnit() != null && !item.getUnit().isBlank()) {
                String unitName = Normalizer.normalize(item.getUnit().strip(), Normalizer.Form.NFC);
                String unitKey = unitName.toLowerCase(Locale.ROOT);
                unit = measurementUnitRepository.findByNameKey(unitKey)
                        .or(() -> measurementUnitRepository.findByCodeKey(unitKey))
                        .orElseGet(() -> {
                            MeasurementUnit mu = new MeasurementUnit();
                            String code = unitName.length() > 20 ? unitName.substring(0, 20).toUpperCase(Locale.ROOT) : unitName.toUpperCase(Locale.ROOT);
                            String codeKey = code.toLowerCase(Locale.ROOT);
                            if (measurementUnitRepository.existsByCodeKeyAndIdNot(codeKey, -1L)) {
                                code = code + "_" + (System.currentTimeMillis() % 1000);
                                codeKey = code.toLowerCase(Locale.ROOT);
                            }
                            mu.setCode(code);
                            mu.setCodeKey(codeKey);
                            mu.setName(unitName);
                            mu.setNameKey(unitKey);
                            return measurementUnitRepository.saveAndFlush(mu);
                        });
            }

            var lots = inventoryRepository.findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(warehouse.getId(), product.getId());
            var template = lots.stream().findFirst().orElse(null);
            // Only an unused zero-stock catalog row may become the first receipt lot.
            // Later receipts always insert a row, including receipts at the same price.
            InventoryItem inventoryItem = lots.stream()
                    .filter(lot -> !lot.isDeleted() && lot.getPurchaseInvoiceItemId() == null && lot.getStock().signum() == 0)
                    .findFirst().orElseGet(InventoryItem::new);
            if (inventoryItem.getId() == null && template != null) {
                inventoryItem.setBrand(template.getBrand());
                inventoryItem.setImageUrl(template.getImageUrl());
            }
            inventoryItem.setWarehouse(warehouse);
            inventoryItem.setProduct(product);
            inventoryItem.setUnit(unit != null ? unit : (template == null ? null : template.getUnit()));
            inventoryItem.setStock(BigDecimal.valueOf(item.getQuantity() != null ? item.getQuantity() : 0.0));
            inventoryItem.setPrice(BigDecimal.valueOf(item.getUnitPrice() != null ? item.getUnitPrice() : 0L));
            inventoryItem.setPurchaseInvoiceItemId(item.getId());

            inventoryRepository.save(inventoryItem);
        }
        if (speechNormalizer != null) {
            speechNormalizer.evictLexiconCache();
        }
    }

    private Supplier resolveSupplier(PurchaseInvoiceRequest request) {
        if (request.supplierId() != null) {
            return supplierRepository.findById(request.supplierId())
                    .orElseThrow(() -> new ResourceNotFoundException("Nhà cung cấp đã chọn không tồn tại."));
        }
        if (request.supplierName() != null && !request.supplierName().isBlank()) {
            String name = Normalizer.normalize(request.supplierName().strip(), Normalizer.Form.NFC);
            var matches = supplierRepository.findByNameIgnoreCase(name);
            if (matches.size() > 1) throw new BadRequestException("Có nhiều nhà cung cấp cùng tên ở các nhóm khác nhau. Vui lòng chọn nhà cung cấp cụ thể.");
            return matches.stream().findFirst().orElseGet(() -> {
                Supplier newSupplier = new Supplier();
                newSupplier.setName(name);

                newSupplier.setRepresentative("Đại diện NCC");
                newSupplier.setPhone("0988111222");

                ProductType defaultType = productTypeRepository.findAll().stream().findFirst().orElseGet(() -> {
                    ProductType created = new ProductType();
                    created.setName("Vật tư chung");
                    created.setNameKey("vật tư chung");
                    return productTypeRepository.saveAndFlush(created);
                });
                newSupplier.setProductType(defaultType);
                newSupplier.setNameKey(SupplierService.nameKey(name, defaultType.getId()));
                return supplierRepository.saveAndFlush(newSupplier);
            });
        }
        throw new BadRequestException("Vui lòng chọn hoặc nhập tên nhà cung cấp.");
    }

    private String generateNextCode() {
        long count = invoiceRepository.count();
        String code = String.format(Locale.ROOT, "NH%06d", count);
        while (invoiceRepository.findByCode(code).isPresent()) {
            count++;
            code = String.format(Locale.ROOT, "NH%06d", count);
        }
        return code;
    }

    private static void requireNotFlockInvoice(PurchaseInvoice invoice) {
        if (invoice.getFlock() != null) {
            throw new BadRequestException("Hóa đơn này được tạo khi nhập đàn " + CycleService.flockCode(invoice.getFlock())
                    + ". Số lượng và giá con giống được quản lý ở đàn, không sửa, hủy hay nhập kho trên hóa đơn.", "PURCHASE_FLOCK_LINKED");
        }
    }

    private PurchaseInvoice find(Long id) {
        return invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hóa đơn nhập hàng."));
    }

    private PurchaseInvoice findForUpdate(Long id) {
        return invoiceRepository.findForUpdate(id)
                .or(() -> invoiceRepository.findById(id))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hóa đơn nhập hàng."));
    }

    private PurchaseInvoiceResponse toResponse(PurchaseInvoice invoice) {
        List<PurchaseInvoiceItemResponse> items = invoice.getItems().stream().map(it ->
                new PurchaseInvoiceItemResponse(
                        it.getId(),
                        it.getProductCategory() != null ? it.getProductCategory().getId() : null,
                        it.getProductName(),
                        it.getQuantity(),
                        it.getUnit(),
                        it.getUnitPrice(),
                        it.getVatRate(),
                        it.getAmount(),
                        it.getWarehouse() == null ? null : it.getWarehouse().getId(),
                        it.getDiscountAmount()
                )
        ).toList();

        List<Long> tagIds = invoice.getTags() == null ? List.of() : invoice.getTags().stream().map(PurchaseTag::getId).toList();
        List<String> tagNames = invoice.getTags() == null ? List.of() : invoice.getTags().stream().map(PurchaseTag::getName).toList();
        long debt = Math.max(0L, invoice.getTotalAmount() - invoice.getPaidAmount());
        Flock flock = invoice.getFlock();
        FarmingCycle cycle = flock == null ? null : flock.getCycle();

        return new PurchaseInvoiceResponse(
                invoice.getId(),
                invoice.getCode(),
                invoice.getInvoiceDate(),
                invoice.getSupplier().getId(),
                invoice.getSupplier().getName(),
                invoice.getSupplier().getPhone(),
                invoice.getTotalAmount(),
                invoice.getPaidAmount(),
                debt,
                invoice.getPaymentStatus(),
                invoice.getStockStatus(),
                invoice.getDiscountAmount(),
                invoice.getOtherCost(),
                invoice.getReferenceCode(),
                invoice.getNote(),
                invoice.getAttachmentUrl(),
                tagIds,
                tagNames,
                items,
                invoice.getCreatedAt(),
                invoice.getImportedDate(),
                flock == null ? null : flock.getId(),
                CycleService.flockCode(flock),
                flock == null ? null : flock.getName(),
                cycle == null ? null : cycle.getId(),
                cycle == null ? null : cycle.getCycleNumber(),
                cycle == null ? null : cycle.getBarn().getId(),
                cycle == null ? null : cycle.getBarn().getName()
        );
    }

    private void recordPayment(PurchaseInvoice invoice, long amount, LocalDate date, String method, String note) {
        if (amount <= 0) return;
        PurchasePayment payment = new PurchasePayment();
        payment.setInvoice(invoice);
        payment.setSupplier(invoice.getSupplier());
        payment.setAmount(amount);
        payment.setPaymentDate(date != null ? date : LocalDate.now(java.time.ZoneId.of("Asia/Bangkok")));
        payment.setPaymentMethod(method);
        payment.setNote(note == null || note.isBlank() ? "Thanh toán công nợ hóa đơn " + invoice.getCode() : note.strip());
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        payment.setCreatedBy(auth != null && auth.getName() != null ? auth.getName() : "Hệ thống");
        paymentRepository.save(payment);
    }

    private static String trimOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
