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

    @ParameterizedTest(name = "{0} / {1} — saves {2}")
    @CsvSource({
        "createFarmingProgram,UTCID01,STANDARD", "createFarmingProgram,UTCID02,MAXIMUM",
        "createFarmingProgram,UTCID19,DRINKING_ONLY", "createFarmingProgram,UTCID20,CARE_ONLY",
        "updateFarmingProgram,UTCID01,STANDARD", "updateFarmingProgram,UTCID02,RENAME",
        "updateFarmingProgram,UTCID04,NAME_LIMIT", "updateFarmingProgram,UTCID07,DURATION_LIMIT",
        "updateFarmingProgram,UTCID12,MEAL_LIMIT", "updateFarmingProgram,UTCID17,INJECT",
        "updateFarmingProgram,UTCID20,ADD_DRINKING", "updateFarmingProgram,UTCID21,ADD_CARE"
    })
    void savesProgram(String sheet, String id, Variant variant) {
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

    @ParameterizedTest(name = "{0} / {1} — validates {2}")
    @CsvSource({
        "createFarmingProgram,UTCID04,name,NO_NAME", "createFarmingProgram,UTCID05,breed,NO_BREED",
        "createFarmingProgram,UTCID07,durationDays,NEGATIVE_DURATION",
        "createFarmingProgram,UTCID08,durationDays,TOO_LONG",
        "createFarmingProgram,UTCID11,steps[0].dayFrom,NEGATIVE_DAY",
        "createFarmingProgram,UTCID12,steps[0].name,NO_FEED_NAME",
        "createFarmingProgram,UTCID13,steps[0].mealsPerDay,NEGATIVE_MEAL",
        "createFarmingProgram,UTCID14,steps[1].name,NO_VACCINE_NAME",
        "createFarmingProgram,UTCID17,steps[3].name,NO_CARE_NAME",
        "updateFarmingProgram,UTCID03,name,NO_NAME", "updateFarmingProgram,UTCID06,durationDays,TOO_LONG",
        "updateFarmingProgram,UTCID11,steps[0].mealsPerDay,TOO_MANY_MEALS",
        "updateFarmingProgram,UTCID19,steps[3].name,NO_CARE_NAME"
    })
    void rejectsInvalidFields(String sheet, String id, String property, Variant variant) {
        RequestContract.assertViolation(request(variant), property);
    }

    @ParameterizedTest(name = "{0} / {1} — rejects {2}")
    @CsvSource({
        "createFarmingProgram,UTCID09,WEIGHT_RANGE,PROGRAM_WEIGHT_RANGE",
        "createFarmingProgram,UTCID10,REVERSED_STEP_CREATE,PROGRAM_STEP_RANGE",
        "createFarmingProgram,UTCID15,NO_MEDICINE_DOSE,PROGRAM_MEDICINE_DOSE",
        "createFarmingProgram,UTCID16,NO_DRINKING_UNIT,PROGRAM_MEDICINE_DOSE",
        "createFarmingProgram,UTCID18,REMOVE_FEED,PROGRAM_FEED_REQUIRED",
        "updateFarmingProgram,UTCID08,WEIGHT_RANGE_UPDATE,PROGRAM_WEIGHT_RANGE",
        "updateFarmingProgram,UTCID09,REVERSED_STEP,PROGRAM_STEP_RANGE",
        "updateFarmingProgram,UTCID10,STEP_EXCEEDS_DURATION,PROGRAM_STEP_OUT_OF_DURATION",
        "updateFarmingProgram,UTCID13,REMOVE_FEED,PROGRAM_FEED_REQUIRED",
        "updateFarmingProgram,UTCID14,ZERO_FEED,PROGRAM_FEED_INCOMPLETE",
        "updateFarmingProgram,UTCID15,OVERLAP,PROGRAM_FEED_OVERLAP",
        "updateFarmingProgram,UTCID16,NO_DRINKING_DOSE,PROGRAM_MEDICINE_DOSE",
        "updateFarmingProgram,UTCID18,NO_MEDICINE_DOSE,PROGRAM_MEDICINE_DOSE"
    })
    void rejectsInvalidProgram(String sheet, String id, Variant variant, String errorCode) {
        var request = request(variant);
        RequestContract.assertValid(request);

        var error = assertThrows(BadRequestException.class, () -> save(sheet, request));

        assertEquals(errorCode, error.getErrorCode());
        verify(programs, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "{0} / {1} — rejects an existing program name")
    @CsvSource({"createFarmingProgram,UTCID03", "updateFarmingProgram,UTCID05"})
    void rejectsDuplicateName(String sheet, String id) {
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
        MEAL_LIMIT, INJECT, ADD_DRINKING, ADD_CARE, NO_NAME, NO_BREED, NEGATIVE_DURATION,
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
