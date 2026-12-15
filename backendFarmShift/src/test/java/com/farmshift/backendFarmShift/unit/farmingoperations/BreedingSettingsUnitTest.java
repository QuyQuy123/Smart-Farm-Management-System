package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.FarmingProgramRequest;
import com.farmshift.backendFarmShift.dto.request.FarmingProgramRequest.Step;
import com.farmshift.backendFarmShift.dto.response.FarmingProgramResponse;
import com.farmshift.backendFarmShift.entity.AdministrationMethod;
import com.farmshift.backendFarmShift.entity.FarmingProgram;
import com.farmshift.backendFarmShift.entity.ProgramStepCategory;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.FarmingProgramRepository;
import com.farmshift.backendFarmShift.repository.FlockRepository;
import com.farmshift.backendFarmShift.repository.InventoryItemRepository;
import com.farmshift.backendFarmShift.service.FarmingProgramService;
import com.farmshift.backendFarmShift.unit.RequestContract;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Optional;

import static com.farmshift.backendFarmShift.entity.AdministrationMethod.*;
import static com.farmshift.backendFarmShift.entity.ProgramStepCategory.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BreedingSettingsUnitTest {
    private final FarmingProgramRepository programs = mock(FarmingProgramRepository.class);
    private final FarmingProgramService service = new FarmingProgramService(
            programs, mock(FlockRepository.class), mock(InventoryItemRepository.class));

    @BeforeEach
    void existingProgram() {
        var existing = new FarmingProgram();
        existing.setId(21L);
        when(programs.findById(21L)).thenReturn(Optional.of(existing));
        when(programs.saveAndFlush(any(FarmingProgram.class))).thenAnswer(call -> {
            FarmingProgram saved = call.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(22L);
            }
            return saved;
        });
    }

    @Nested
    @DisplayName("createFarmingProgram")
    class CreateFarmingProgram {
        @ParameterizedTest(name = "createFarmingProgram / {0} — saves {1}")
        @CsvSource({"UTCID01,STANDARD",
                "UTCID02,MAXIMUM",
                "UTCID19,DRINKING_ONLY",
                "UTCID20,CARE_ONLY"})
        void savesProgram(String id, Variant variant) {
            assertSavesProgram("createFarmingProgram", variant);
        }

        @ParameterizedTest(name = "createFarmingProgram / {0} — validates {1}")
        @CsvSource({"UTCID04,name,NO_NAME",
                "UTCID05,breed,NO_BREED",
                "UTCID06,breed,BREED_TOO_LONG",
                "UTCID07,durationDays,NEGATIVE_DURATION",
                "UTCID08,durationDays,TOO_LONG",
                "UTCID11,steps[0].dayFrom,NEGATIVE_DAY",
                "UTCID12,steps[0].name,NO_FEED_NAME",
                "UTCID13,steps[0].mealsPerDay,NEGATIVE_MEAL",
                "UTCID14,steps[1].name,NO_VACCINE_NAME",
                "UTCID17,steps[3].name,NO_CARE_NAME"})
        void rejectsInvalidFields(String id, String property, Variant variant) {
            assertRejectsInvalidFields(property, variant);
        }

        @ParameterizedTest(name = "createFarmingProgram / {0} — rejects {1}")
        @CsvSource({"UTCID09,WEIGHT_RANGE,PROGRAM_WEIGHT_RANGE",
                "UTCID10,REVERSED_STEP_CREATE,PROGRAM_STEP_RANGE",
                "UTCID15,NO_MEDICINE_DOSE,PROGRAM_MEDICINE_DOSE",
                "UTCID16,NO_DRINKING_UNIT,PROGRAM_MEDICINE_DOSE",
                "UTCID18,REMOVE_FEED,PROGRAM_FEED_REQUIRED"})
        void rejectsInvalidProgram(String id, Variant variant, String errorCode) {
            assertRejectsInvalidProgram("createFarmingProgram", variant, errorCode);
        }

        @Test
        @DisplayName("createFarmingProgram / UTCID03 — rejects an existing program name")
        void rejectsDuplicateName() {
            assertDuplicateName("createFarmingProgram");
        }
    }

    @Nested
    @DisplayName("updateFarmingProgram")
    class UpdateFarmingProgram {
        @ParameterizedTest(name = "updateFarmingProgram / {0} — saves {1}")
        @CsvSource({"UTCID01,STANDARD",
                "UTCID02,RENAME",
                "UTCID04,NAME_LIMIT",
                "UTCID07,DURATION_LIMIT",
                "UTCID12,MEAL_LIMIT",
                "UTCID17,INJECT",
                "UTCID20,ADD_DRINKING",
                "UTCID21,ADD_CARE"})
        void savesProgram(String id, Variant variant) {
            assertSavesProgram("updateFarmingProgram", variant);
        }

        @ParameterizedTest(name = "updateFarmingProgram / {0} — validates {1}")
        @CsvSource({"UTCID03,name,NO_NAME",
                "UTCID06,durationDays,TOO_LONG",
                "UTCID11,steps[0].mealsPerDay,TOO_MANY_MEALS",
                "UTCID19,steps[3].name,NO_CARE_NAME"})
        void rejectsInvalidFields(String id, String property, Variant variant) {
            assertRejectsInvalidFields(property, variant);
        }

        @ParameterizedTest(name = "updateFarmingProgram / {0} — rejects {1}")
        @CsvSource({"UTCID08,WEIGHT_RANGE_UPDATE,PROGRAM_WEIGHT_RANGE",
                "UTCID09,REVERSED_STEP,PROGRAM_STEP_RANGE",
                "UTCID10,STEP_EXCEEDS_DURATION,PROGRAM_STEP_OUT_OF_DURATION",
                "UTCID13,REMOVE_FEED,PROGRAM_FEED_REQUIRED",
                "UTCID14,ZERO_FEED,PROGRAM_FEED_INCOMPLETE",
                "UTCID15,OVERLAP,PROGRAM_FEED_OVERLAP",
                "UTCID16,NO_DRINKING_DOSE,PROGRAM_MEDICINE_DOSE",
                "UTCID18,NO_MEDICINE_DOSE,PROGRAM_MEDICINE_DOSE"})
        void rejectsInvalidProgram(String id, Variant variant, String errorCode) {
            assertRejectsInvalidProgram("updateFarmingProgram", variant, errorCode);
        }

        @Test
        @DisplayName("updateFarmingProgram / UTCID05 — rejects an existing program name")
        void rejectsDuplicateName() {
            assertDuplicateName("updateFarmingProgram");
        }
    }

    private void assertSavesProgram(String sheet, Variant variant) {
        var request = request(variant);
        RequestContract.assertValid(request);

        var result = save(sheet, request);

        assertAll(
                () -> assertEquals(request.name(), result.name()),
                () -> assertEquals(request.breed(), result.breed()),
                () -> assertEquals(request.durationDays(), result.durationDays()),
                () -> assertEquals(request.steps().stream().map(Step::category).toList(),
                        result.steps().stream().map(step -> step.category()).toList()),
                () -> assertEquals(request.steps().getFirst().mealsPerDay(), result.steps().getFirst().mealsPerDay()),
                () -> assertEquals(request.steps().stream().filter(step -> step.category() == VACCINE)
                                .map(Step::method).toList(),
                        result.steps().stream().filter(step -> step.category() == VACCINE)
                                .map(step -> step.method()).toList()));
    }

    private void assertRejectsInvalidFields(String property, Variant variant) {
        RequestContract.assertViolation(request(variant), property);
    }

    private void assertRejectsInvalidProgram(String sheet, Variant variant, String errorCode) {
        var request = request(variant);
        RequestContract.assertValid(request);

        var error = assertThrows(BadRequestException.class, () -> save(sheet, request));

        assertEquals(errorCode, error.getErrorCode());
        verify(programs, never()).saveAndFlush(any());
    }

    private void assertDuplicateName(String sheet) {
        var request = request(Variant.DUPLICATE);
        when(programs.existsByNameKey("gà mía thương phẩm")).thenReturn(true);
        when(programs.existsByNameKeyAndIdNot("gà mía thương phẩm", 21L)).thenReturn(true);

        var error = assertThrows(ConflictException.class, () -> save(sheet, request));

        assertEquals("PROGRAM_DUPLICATE", error.getErrorCode());
        verify(programs, never()).saveAndFlush(any());
    }

    private FarmingProgramResponse save(String sheet, FarmingProgramRequest request) {
        return "updateFarmingProgram".equals(sheet) ? service.update(21L, request) : service.create(request);
    }

    private enum Variant {
        STANDARD, MAXIMUM, DRINKING_ONLY, CARE_ONLY, RENAME, NAME_LIMIT, DURATION_LIMIT,
        MEAL_LIMIT, INJECT, ADD_DRINKING, ADD_CARE, NO_NAME, NO_BREED, BREED_TOO_LONG, NEGATIVE_DURATION,
        TOO_LONG, NEGATIVE_DAY, NO_FEED_NAME, NEGATIVE_MEAL, NO_VACCINE_NAME, NO_CARE_NAME,
        TOO_MANY_MEALS, WEIGHT_RANGE, WEIGHT_RANGE_UPDATE, REVERSED_STEP_CREATE, REVERSED_STEP,
        NO_MEDICINE_DOSE, NO_DRINKING_UNIT, REMOVE_FEED, STEP_EXCEEDS_DURATION,
        ZERO_FEED, OVERLAP, NO_DRINKING_DOSE, DUPLICATE
    }

    private static FarmingProgramRequest request(Variant variant) {
        String name = "Gà Mía QA 95 ngày";
        String breed = "Gà Mía";
        int duration = 95;
        var minWeight = new BigDecimal("1.8");
        var maxWeight = new BigDecimal("2.2");
        var steps = new ArrayList<Step>();

        switch (variant) {
            case MAXIMUM -> {
                name = "A".repeat(150);
                breed = "B".repeat(100);
                duration = 365;
            }
            case RENAME -> name = "Gà Mía QA 95 ngày cập nhật";
            case NAME_LIMIT -> name = "A".repeat(150);
            case DURATION_LIMIT -> duration = 365;
            case NO_NAME -> name = null;
            case NO_BREED -> breed = null;
            case BREED_TOO_LONG -> breed = "B".repeat(101);
            case NEGATIVE_DURATION -> duration = -1;
            case TOO_LONG -> duration = 366;
            case WEIGHT_RANGE -> maxWeight = new BigDecimal("1.6");
            case WEIGHT_RANGE_UPDATE -> minWeight = new BigDecimal("3");
            case DUPLICATE -> name = "Gà Mía thương phẩm";
            default -> { }
        }

        int firstDay = switch (variant) {
            case NEGATIVE_DAY -> -1;
            case REVERSED_STEP_CREATE -> 31;
            case REVERSED_STEP -> 16;
            default -> 1;
        };
        int lastDay = switch (variant) {
            case REVERSED_STEP_CREATE -> 30;
            case STEP_EXCEEDS_DURATION -> 96;
            default -> 15;
        };
        int meals = switch (variant) {
            case MAXIMUM, MEAL_LIMIT -> 8;
            case NEGATIVE_MEAL -> -1;
            case TOO_MANY_MEALS -> 9;
            default -> 4;
        };
        if (variant != Variant.REMOVE_FEED) {
            steps.add(step(FEED, variant == Variant.NO_FEED_NAME ? null : "Cám Gà con CP 511",
                    firstDay, lastDay, variant == Variant.ZERO_FEED ? 0 : 40, "g/con/ngày", meals, null));
        }
        if (variant != Variant.DRINKING_ONLY && variant != Variant.CARE_ONLY) {
            steps.add(step(VACCINE, variant == Variant.NO_VACCINE_NAME ? null : "Vắc xin Marek",
                    7, 7, 2, "liều/con", null, variant == Variant.INJECT ? INJECTION : DRINKING_WATER));
            steps.add(step(MEDICINE, "Men tiêu hóa", 8, 10,
                    variant == Variant.NO_MEDICINE_DOSE ? 0 : 3, "g/kg cám", null, MIX_FEED));
        }
        if (variant == Variant.OVERLAP) {
            steps.add(step(FEED, "Cám bổ sung", 15, 20, 40, "g/con/ngày", 4, null));
        }
        if (variant == Variant.ADD_DRINKING || variant == Variant.DRINKING_ONLY
                || variant == Variant.NO_DRINKING_DOSE || variant == Variant.NO_DRINKING_UNIT) {
            steps.add(step(DRINKING_MEDICINE, "Điện giải Han-Electrolyte", 1, 3,
                    variant == Variant.NO_DRINKING_DOSE ? null : 1,
                    variant == Variant.NO_DRINKING_UNIT ? null : "g/lít nước", null, HAND_DRINKER));
        }
        if (variant == Variant.ADD_CARE || variant == Variant.CARE_ONLY || variant == Variant.NO_CARE_NAME) {
            steps.add(step(CARE_PROCEDURE, variant == Variant.NO_CARE_NAME ? null : "Làm mỏ",
                    16, 16, null, null, null, PROCEDURE));
        }
        return new FarmingProgramRequest(name, breed, duration, minWeight, maxWeight, "Khu nuôi gà Mía", steps);
    }

    private static Step step(ProgramStepCategory category, String name, int from, int to, Integer quantity,
                             String unit, Integer meals, AdministrationMethod method) {
        return new Step(category, name, from, to, quantity == null ? null : BigDecimal.valueOf(quantity),
                unit, meals, method, null, null, null, null, null, null, null);
    }
}
