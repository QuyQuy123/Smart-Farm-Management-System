package com.farmshift.backendFarmShift.repository;

import com.farmshift.backendFarmShift.entity.ProductCategory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductCategoryRepository extends JpaRepository<ProductCategory, Long> {
    @EntityGraph(attributePaths = "warehouse")
    List<ProductCategory> findAllWithWarehouseBy();
    @org.springframework.data.jpa.repository.Query("select count(p) from ProductCategory p where lower(trim(p.specification)) = lower(:unitName)")
    long countByUnitName(@org.springframework.data.repository.query.Param("unitName") String unitName);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update ProductCategory p set p.specification = :newName where lower(trim(p.specification)) = lower(:oldName)")
    int renameUnitSpecifications(@org.springframework.data.repository.query.Param("oldName") String oldName,
                                @org.springframework.data.repository.query.Param("newName") String newName);
    boolean existsByWarehouse_Id(Long warehouseId);
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update ProductCategory p set p.warehouse = :target where p.warehouse.id = :sourceId")
    int relocateWarehouse(@org.springframework.data.repository.query.Param("sourceId") Long sourceId,
                          @org.springframework.data.repository.query.Param("target") com.farmshift.backendFarmShift.entity.WarehouseCategory target);
    java.util.Optional<ProductCategory> findByNameKey(String nameKey);
    boolean existsByNameKey(String nameKey);
    boolean existsByNameKeyAndIdNot(String nameKey, Long id);
}
