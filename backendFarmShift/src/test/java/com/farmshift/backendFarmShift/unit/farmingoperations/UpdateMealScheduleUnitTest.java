package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.entity.Farm;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.FarmRepository;
import com.farmshift.backendFarmShift.service.FarmService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("updateMealSchedule")
class UpdateMealScheduleUnitTest {
    private final FarmRepository farms = mock(FarmRepository.class);
    private final FarmService service = new FarmService(farms);

    @Test
    @DisplayName("updateMealSchedule / UTCID01 — saves 07:00 as the first meal")
    void savesFirstMealTime() {
        var farm = new Farm();
        farm.setId(1L);
        when(farms.findById(1L)).thenReturn(Optional.of(farm));
        when(farms.saveAndFlush(farm)).thenReturn(farm);

        var result = service.updateMealSchedule(LocalTime.of(7, 0));

        assertEquals(LocalTime.of(7, 0), result.getFirstMealTime());
        verify(farms).saveAndFlush(farm);
    }

    @ParameterizedTest(name = "updateMealSchedule / {0} — rejects {1}")
    @CsvSource({"UTCID02,03:59", "UTCID03,10:01"})
    void rejectsTimesOutsideFeedingWindow(String id, String time) {
        var error = assertThrows(BadRequestException.class,
                () -> service.updateMealSchedule(LocalTime.parse(time)));

        assertEquals("MEAL_TIME_RANGE", error.getErrorCode());
        verifyNoInteractions(farms);
    }
}
