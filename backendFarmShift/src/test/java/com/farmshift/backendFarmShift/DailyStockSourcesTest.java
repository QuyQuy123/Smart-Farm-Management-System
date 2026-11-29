package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.entity.*;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.DailyStockSources;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class DailyStockSourcesTest {
    @Test
    void generalWarehouseAcceptsRelocatedFeedWithoutLosingBarnScopeOrUnitValidation() {
        var sources = new DailyStockSources(mock(WarehouseCategoryRepository.class), mock(InventoryItemRepository.class), mock(FarmAreaRepository.class));
        var warehouse = new WarehouseCategory(); warehouse.setId(1L); warehouse.setKind("MEDICINE"); warehouse.setGeneralWarehouse(true);
        var product = new ProductCategory(); product.setId(2L); product.setName("Cám 01");
        var unit = new MeasurementUnit(); unit.setId(3L); unit.setContentQuantity(BigDecimal.valueOf(25)); unit.setContentUnit(UsageUnit.KG);
        var item = new InventoryItem(); item.setId(4L); item.setWarehouse(warehouse); item.setProduct(product); item.setUnit(unit);
        var barn = new Barn(); barn.setId(5L);
        var cycle = new FarmingCycle(); cycle.setBarn(barn);
        var step = new FarmingProgramStep(); step.setCategory(ProgramStepCategory.FEED); step.setName("Cám 01");
        var allowed = Map.of(5L, Set.of(1L));
        assertEquals(List.of(List.of(item)), sources.resolve(cycle, step, null, List.of(item), allowed));
        assertTrue(sources.resolve(cycle, step, null, List.of(item), Map.of(5L, Set.of(99L))).isEmpty());
        unit.setContentUnit(UsageUnit.ML);
        assertTrue(sources.resolve(cycle, step, null, List.of(item), allowed).isEmpty());
        unit.setContentUnit(UsageUnit.KG);
        warehouse.setGeneralWarehouse(null);
        assertTrue(sources.resolve(cycle, step, null, List.of(item), allowed).isEmpty());
        warehouse.setGeneralWarehouse(true); warehouse.setDeleted(true);
        assertTrue(sources.resolve(cycle, step, null, List.of(item), allowed).isEmpty());
    }
}
