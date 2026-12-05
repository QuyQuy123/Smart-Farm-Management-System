package com.farmshift.backendFarmShift.unit.farmmanagement;

import com.farmshift.backendFarmShift.dto.request.BarnRequest;
import com.farmshift.backendFarmShift.dto.request.FarmAreaRequest;
import com.farmshift.backendFarmShift.dto.request.UpdateFarmRequest;
import com.farmshift.backendFarmShift.entity.Barn;
import com.farmshift.backendFarmShift.entity.Farm;
import com.farmshift.backendFarmShift.entity.FarmArea;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.*;
import com.farmshift.backendFarmShift.service.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FarmStructureBusinessRulesUnitTest {
    private final FarmAreaRepository areas = mock(FarmAreaRepository.class);
    private final BarnRepository barns = mock(BarnRepository.class);
    private final BarnResponsibilityService workers = mock(BarnResponsibilityService.class);
    private final FarmAreaService areaService = new FarmAreaService(areas, barns, mock(AreaWarehouseService.class),
            mock(WarehouseCategoryRepository.class), workers);
    private final BarnService barnService = new BarnService(barns, areaService, mock(FarmingCycleRepository.class),
            mock(BarnWorkerRepository.class), mock(WorkTaskRepository.class), mock(WorkTaskCheckRepository.class), workers);

    @Test
    @DisplayName("updateCurrentFarm / UTCID01 — persists the current farm profile")
    void storesFarmMetadata() {
        var farms = mock(FarmRepository.class);
        var service = new FarmService(farms);
        when(farms.saveAndFlush(any(Farm.class))).thenAnswer(call -> call.getArgument(0));
        var request = new UpdateFarmRequest();
        request.setName("an binh farm");
        request.setOwner("nguyen van an");
        request.setPhone("0901234567");
        request.setScale("35000");
        request.setAddress("Vĩnh Phúc");
        request.setType("gà thịt");

        var farm = service.updateCurrentFarm(request);

        assertEquals(1L, farm.getId());
        assertEquals(request.getName(), farm.getName());
        assertEquals(request.getOwner(), farm.getOwner());
        assertEquals(request.getPhone(), farm.getPhone());
        assertEquals(request.getScale(), farm.getScale());
        assertEquals(request.getAddress(), farm.getAddress());
        assertEquals(request.getType(), farm.getType());
        verify(farms).saveAndFlush(farm);
    }

    @ParameterizedTest(name = "{0} / UTCID02 — rejects a name already used by a farming area")
    @CsvSource({"createFarmArea,false", "updateFarmArea,true"})
    void rejectsDuplicateArea(String sheet, boolean update) {
        var request = new FarmAreaRequest("Khu Gà Ri", null, null, null);
        currentArea();
        when(areas.existsByNameKey("khu gà ri")).thenReturn(true);
        when(areas.existsByNameKeyAndIdNot("khu gà ri", 1L)).thenReturn(true);

        var error = assertThrows(ConflictException.class,
                () -> { if (update) areaService.update(1L, request); else areaService.create(request); });

        assertEquals("FARM_AREA_DUPLICATE", error.getErrorCode());
        verify(areas, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / {1} — rejects duplicate barn names after whitespace normalization")
    @CsvSource({"createBarn,UTCID02,false,Nhà A1", "createBarn,UTCID03,false,Nhà     A1",
            "updateBarn,UTCID02,true,Nhà A1", "updateBarn,UTCID03,true,Nhà     A1"})
    void rejectsDuplicateBarn(String sheet, String id, boolean update, String name) {
        var area = currentArea();
        var barn = new Barn();
        barn.setId(2L);
        barn.setArea(area);
        when(barns.findById(2L)).thenReturn(Optional.of(barn));
        when(barns.existsByAreaIdAndNameKey(1L, "nhà a1")).thenReturn(true);
        when(barns.existsByAreaIdAndNameKeyAndIdNot(1L, "nhà a1", 2L)).thenReturn(true);
        var request = new BarnRequest(1L, name, 4000, BigDecimal.valueOf(500), "Khu nuôi gà Mía");

        var error = assertThrows(ConflictException.class,
                () -> { if (update) barnService.update(2L, request); else barnService.create(request); });

        assertEquals("BARN_DUPLICATE", error.getErrorCode());
        verify(barns, never()).saveAndFlush(any());
    }

    private FarmArea currentArea() {
        var area = new FarmArea();
        area.setId(1L);
        area.setName("Khu Mía Thịt");
        when(areas.findById(1L)).thenReturn(Optional.of(area));
        return area;
    }
}
