package com.farmshift.backendFarmShift.repository;

import com.farmshift.backendFarmShift.entity.InternalStockVoucherItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InternalStockVoucherItemRepository extends JpaRepository<InternalStockVoucherItem, Long> {
    boolean existsByProduct_Id(Long productId);

    @org.springframework.data.jpa.repository.Query("""
        select i from InternalStockVoucherItem i
        join fetch i.voucher v
        left join fetch i.sourceInventoryItem
        left join fetch i.unit
        where i.targetInventoryItem.id in :ids and v.status = 'COMPLETED' and v.movementType = 'TRANSFER'
        order by v.movementDate, v.id, i.id
        """)
    java.util.List<InternalStockVoucherItem> findIncomingReceipts(
            @org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);
}
