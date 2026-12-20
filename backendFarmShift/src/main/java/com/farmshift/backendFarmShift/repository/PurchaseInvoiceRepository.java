package com.farmshift.backendFarmShift.repository;

import com.farmshift.backendFarmShift.entity.PurchaseInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PurchaseInvoiceRepository extends JpaRepository<PurchaseInvoice, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PurchaseInvoice p WHERE p.id = :id")
    Optional<PurchaseInvoice> findForUpdate(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PurchaseInvoice p where p.flock.id = :flockId order by p.id")
    List<PurchaseInvoice> findAllForFlockForUpdate(@Param("flockId") Long flockId);

    Optional<PurchaseInvoice> findByCode(String code);

    @Query("SELECT p FROM PurchaseInvoice p " +
           "LEFT JOIN FETCH p.supplier s " +
           "LEFT JOIN FETCH p.flock f " +
           "LEFT JOIN FETCH f.cycle c " +
           "LEFT JOIN FETCH c.barn b " +
           "WHERE (:search IS NULL OR :search = '' OR LOWER(p.code) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(s.name) LIKE LOWER(CONCAT('%', :search, '%'))) " +
           "AND (:paymentStatus IS NULL OR :paymentStatus = '' OR :paymentStatus = 'ALL' OR p.paymentStatus LIKE CONCAT('%', :paymentStatus, '%')) " +
           "ORDER BY p.invoiceDate DESC, p.id DESC")
    List<PurchaseInvoice> searchInvoices(@Param("search") String search, @Param("paymentStatus") String paymentStatus);

    Optional<PurchaseInvoice> findTopByOrderByIdDesc();

    /** Công nợ nhà cung cấp còn phải trả (hóa đơn chưa hủy, chưa trả đủ). */
    @Query("SELECT COALESCE(SUM(p.totalAmount - p.paidAmount), 0) FROM PurchaseInvoice p WHERE p.stockStatus <> 'Đã hủy' AND p.paidAmount < p.totalAmount")
    Long sumOpenDebt();

    @Query("SELECT COUNT(p) FROM PurchaseInvoice p WHERE p.stockStatus <> 'Đã hủy' AND p.paidAmount < p.totalAmount")
    long countOpenDebt();

    @Query("SELECT COUNT(p) FROM PurchaseInvoice p WHERE p.stockStatus <> 'Đã hủy' AND p.paidAmount < p.totalAmount AND p.invoiceDate <= :cutoffDate")
    long countOverdueDebt(@Param("cutoffDate") java.time.LocalDate cutoffDate);

    @Query("SELECT COALESCE(SUM(p.totalAmount - p.paidAmount), 0) FROM PurchaseInvoice p WHERE p.stockStatus <> 'Đã hủy' AND p.paidAmount < p.totalAmount AND p.invoiceDate <= :cutoffDate")
    Long sumOverdueDebt(@Param("cutoffDate") java.time.LocalDate cutoffDate);

    /** Hóa đơn nhập con giống của các đàn (không tính hóa đơn đã hủy). */
    @Query("SELECT p FROM PurchaseInvoice p WHERE p.flock.id IN :flockIds AND p.stockStatus <> 'Đã hủy' ORDER BY p.id")
    List<PurchaseInvoice> findAllByFlockIdIn(@Param("flockIds") List<Long> flockIds);

    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM PurchaseInvoice p WHERE p.supplier.id = :supplierId AND p.stockStatus <> 'Đã hủy'")
    Long calculateTotalPurchasedBySupplier(@Param("supplierId") Long supplierId);

    @Query("SELECT COALESCE(SUM(p.totalAmount - p.paidAmount), 0) FROM PurchaseInvoice p WHERE p.supplier.id = :supplierId AND p.stockStatus <> 'Đã hủy'")
    Long calculateCurrentDebtBySupplier(@Param("supplierId") Long supplierId);

    @Query("SELECT p.supplier.id, COALESCE(SUM(p.totalAmount), 0), COALESCE(SUM(p.totalAmount - p.paidAmount), 0) " +
           "FROM PurchaseInvoice p WHERE p.stockStatus <> 'Đã hủy' GROUP BY p.supplier.id")
    List<Object[]> summarizeTotalsAndDebtBySupplier();

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"supplier"})
    List<PurchaseInvoice> findBySupplier_IdOrderByInvoiceDateDescIdDesc(Long supplierId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"supplier"})
    List<PurchaseInvoice> findByStockStatusNot(String stockStatus);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"supplier", "flock", "flock.cycle", "flock.cycle.barn", "flock.cycle.barn.area", "items", "items.warehouse"})
    @Query("SELECT DISTINCT p FROM PurchaseInvoice p ORDER BY p.invoiceDate DESC, p.id DESC")
    List<PurchaseInvoice> findAllWithDetailsForReport();

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"supplier", "flock", "flock.cycle", "flock.cycle.barn", "flock.cycle.barn.area", "items", "items.warehouse"})
    @Query("SELECT DISTINCT p FROM PurchaseInvoice p WHERE p.invoiceDate BETWEEN :from AND :to ORDER BY p.invoiceDate DESC, p.id DESC")
    List<PurchaseInvoice> findInDateRangeForReport(@Param("from") java.time.LocalDate from, @Param("to") java.time.LocalDate to);
}
