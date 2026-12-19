package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.CycleExpenseRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet addCycleExpense. Each UTCID is local to this sheet. */
@DisplayName("addCycleExpense")
class AddCycleExpenseUnitTest {
    private static final String VALID_REQUEST = "{\"category\":\"MEDICINE\",\"expenseDate\":\"2026-11-26\",\"amount\":50000,\"note\":null}";

    @ParameterizedTest(name = "addCycleExpense / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(CycleExpenseRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Khoản chi (test value)", ACCEPTED, "", "{\"category\":\"OTHER\"}"),
                Arguments.of("UTCID03", "Số tiền (đ) (test value)", ACCEPTED, "", "{\"amount\":1}"),
                Arguments.of("UTCID04", "Số tiền (đ) (test value)", VIOLATION, "amount", "{\"amount\":0}"),
                Arguments.of("UTCID05", "Số tiền (đ) (test value)", VIOLATION, "amount", "{\"amount\":null}")
        );
    }
}
