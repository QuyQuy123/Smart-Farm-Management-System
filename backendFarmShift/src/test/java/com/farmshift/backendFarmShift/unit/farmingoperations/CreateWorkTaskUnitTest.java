package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.WorkTaskRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createWorkTask. Each UTCID is local to this sheet. */
@DisplayName("createWorkTask")
class CreateWorkTaskUnitTest {
    private static final String VALID_REQUEST = "{\"barnId\":1,\"startDate\":\"2026-11-11\",\"assigneeId\":1,\"dueTime\":\"08:00\",\"title\":\"Cho gà ăn cám\"}";

    @ParameterizedTest(name = "createWorkTask / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(WorkTaskRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Giờ làm, Tên công việc, Lặp lại (Lặp lại mỗi ngày đến ngày)", VIOLATION, "title", "{\"dueTime\":\"20:00\",\"title\":null,\"endDate\":\"2026-11-12\"}"),
                Arguments.of("UTCID03", "Giờ làm (same time with other work), Lặp lại (Lặp lại mỗi ngày đến ngày)", ACCEPTED, "", "{\"dueTime\":\"08:42\",\"endDate\":\"2026-11-12\"}"),
                Arguments.of("UTCID05", "Tên công việc (255 characters), Lặp lại (Lặp lại mỗi ngày đến ngày)", VIOLATION, "title", "{\"title\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"endDate\":\"2026-11-12\"}"),
                Arguments.of("UTCID06", "Lặp lại (Lặp lại mỗi ngày từ ngày 11/11/2026 đến ngày 15/11/2026)", ACCEPTED, "", "{}")
        );
    }
}
