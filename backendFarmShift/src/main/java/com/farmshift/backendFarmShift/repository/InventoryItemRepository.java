package com.farmshift.backendFarmShift.repository;

import com.farmshift.backendFarmShift.entity.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Sort;
import java.util.List;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"warehouse", "warehouse.area", "product", "brand", "unit"})
    List<InventoryItem> findAll();

    // Fetch all fields used by InventoryItemResponse in one query, avoiding per-row lazy loads.
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"warehouse", "product", "brand", "unit"})
    List<InventoryItem> findAllWithDetailsBy(Sort sort);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"warehouse", "warehouse.area", "product", "brand", "unit"})
    @org.springframework.data.jpa.repository.Query("select i from InventoryItem i order by i.warehouse.name asc, i.product.name asc, i.id asc")
    List<InventoryItem> findAllForReport();
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"warehouse", "product", "brand", "unit"})
    java.util.Optional<InventoryItem> findWithDetailsById(Long id);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"warehouse", "product", "brand", "unit"})
    List<InventoryItem> findByWarehouse_Id(Long warehouseId, Sort sort);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"warehouse", "product", "brand", "unit"})
    List<InventoryItem> findByWarehouse_IdIn(java.util.Collection<Long> warehouseIds, Sort sort);
    List<InventoryItem> findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(Long warehouseId, Long productId);
    // Legacy product-only requests are safe only when the warehouse has a single lot.
    default java.util.Optional<InventoryItem> findByWarehouse_IdAndProduct_Id(Long warehouseId, Long productId) {
        var lots = findByWarehouse_IdAndProduct_IdOrderByCreatedAtAscIdAsc(warehouseId, productId).stream()
                .filter(lot -> !lot.isDeleted()).toList();
        if (lots.size() > 1) throw new com.farmshift.backendFarmShift.exception.BadRequestException("Hàng hóa có nhiều lô. Vui lòng chọn dòng tồn kho cụ thể.");
        return lots.stream().findFirst();
    }
    java.util.List<InventoryItem> findByProduct_Id(Long productId);
    java.util.List<InventoryItem> findByProduct_NameContainingIgnoreCase(String name);
    long countByWarehouse_Id(Long warehouseId);
    @org.springframework.data.jpa.repository.Query("select i.warehouse.id, count(i) from InventoryItem i group by i.warehouse.id")
    java.util.List<Object[]> countItemsByWarehouse();
    long countByProduct_Id(Long productId);
    boolean existsByWarehouse_Id(Long warehouseId);
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update InventoryItem i set i.warehouse = :target where i.warehouse.id = :sourceId")
    int relocateWarehouse(@org.springframework.data.repository.query.Param("sourceId") Long sourceId,
                          @org.springframework.data.repository.query.Param("target") com.farmshift.backendFarmShift.entity.WarehouseCategory target);
    boolean existsByProduct_Id(Long productId);
    boolean existsByBrand_Id(Long brandId);
    boolean existsByUnit_Id(Long unitId);
    boolean existsByUnit_IdAndStockGreaterThan(Long unitId, java.math.BigDecimal stock);
    /**
     * Trừ tồn kho nguyên tử, chỉ khi còn đủ: trả về 0 nếu kho không đủ. Hai người xác nhận cùng lúc không thể làm âm kho.
     */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update InventoryItem i set i.stock = i.stock - :quantity where i.id = :id and i.stock >= :quantity")
    int takeStock(@org.springframework.data.repository.query.Param("id") Long id,
                  @org.springframework.data.repository.query.Param("quantity") java.math.BigDecimal quantity);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update InventoryItem i set i.stock = i.stock + :quantity, i.deleted = false where i.id = :id")
    int returnStock(@org.springframework.data.repository.query.Param("id") Long id,
                    @org.springframework.data.repository.query.Param("quantity") java.math.BigDecimal quantity);
    boolean existsByWarehouse_IdAndProduct_IdAndIdNotAndDeletedFalse(Long warehouseId, Long productId, Long id);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update InventoryItem i set i.deleted = true where i.id = :id and i.stock = 0")
    int hideDepleted(@org.springframework.data.repository.query.Param("id") Long id);
}
