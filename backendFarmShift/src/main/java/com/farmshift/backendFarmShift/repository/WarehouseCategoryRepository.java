package com.farmshift.backendFarmShift.repository;

import com.farmshift.backendFarmShift.entity.WarehouseCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WarehouseCategoryRepository extends JpaRepository<WarehouseCategory, Long> {
    @Query("SELECT DISTINCT w FROM WarehouseCategory w JOIN w.workers a WHERE a.id IN :workerIds AND w.deleted = false")
    List<WarehouseCategory> findDistinctByWorkers_IdIn(@Param("workerIds") Collection<Long> workerIds);
    Optional<WarehouseCategory> findByIdAndDeletedFalse(Long id);
    @Override
    @Query("SELECT w FROM WarehouseCategory w WHERE w.deleted = false")
    List<WarehouseCategory> findAll();
    @Override
    @Query("SELECT w FROM WarehouseCategory w WHERE w.deleted = false")
    List<WarehouseCategory> findAll(org.springframework.data.domain.Sort sort);
    @Override
    @Query("SELECT w FROM WarehouseCategory w WHERE w.id IN :ids AND w.deleted = false")
    List<WarehouseCategory> findAllById(@Param("ids") Iterable<Long> ids);
    boolean existsByNameKey(String nameKey);
    boolean existsByNameKeyAndIdNot(String nameKey, Long id);
    Optional<WarehouseCategory> findByNameKey(String nameKey);
    @Query("SELECT w FROM WarehouseCategory w WHERE w.generalWarehouse = true AND w.deleted = false")
    Optional<WarehouseCategory> findByGeneralWarehouseTrue();
    @Query("SELECT COALESCE(MAX(w.sortOrder), -1) FROM WarehouseCategory w WHERE w.deleted = false")
    int findMaxSortOrder();

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WarehouseCategory w WHERE w.deleted = false ORDER BY w.id")
    List<WarehouseCategory> findAllForUpdate();

    @Query("SELECT CASE WHEN COUNT(w) > 0 THEN true ELSE false END FROM WarehouseCategory w LEFT JOIN w.areas a WHERE (w.area.id = :areaId OR a.id = :areaId) AND w.kind = :kind AND w.deleted = false")
    boolean existsByArea_IdAndKind(@Param("areaId") Long areaId, @Param("kind") String kind);

    @Query("SELECT DISTINCT w FROM WarehouseCategory w LEFT JOIN w.areas a WHERE (w.area.id = :areaId OR a.id = :areaId) AND w.deleted = false")
    List<WarehouseCategory> findAllByArea_Id(@Param("areaId") Long areaId);

    @Query("SELECT DISTINCT w FROM WarehouseCategory w LEFT JOIN w.areas a WHERE (w.area.id IN :areaIds OR a.id IN :areaIds) AND w.deleted = false")
    List<WarehouseCategory> findAllByAreaIdIn(@Param("areaIds") Collection<Long> areaIds);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"area", "areas"})
    @Query("SELECT DISTINCT w FROM WarehouseCategory w WHERE w.deleted = false")
    List<WarehouseCategory> findAllWithAreasForReport();
}
