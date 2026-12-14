package com.farmshift.backendFarmShift.unit.farmmanagement;

import com.farmshift.backendFarmShift.dto.request.FarmAreaRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet createFarmArea. Each UTCID is local to this sheet. */
@DisplayName("createFarmArea")
class CreateFarmAreaUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"Khu Mía Thịt\",\"warehouseId\":null,\"description\":\"Khu nuôi gà Mía thương phẩm\"}";

    @ParameterizedTest(name = "createFarmArea / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(FarmAreaRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID03", "Tên khu nuôi (255 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID04", "Tên khu nuôi", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID05", "Kho hàng sử dụng (choose)", ACCEPTED, "", "{\"warehouseId\":5}"),
                Arguments.of("UTCID06", "Kho hàng sử dụng (choose), Ghi chú", ACCEPTED, "", "{\"warehouseId\":5,\"description\":null}"),
                Arguments.of("UTCID07", "Kho hàng sử dụng (choose), Ghi chú (1001 characters)", VIOLATION, "description", "{\"warehouseId\":5,\"description\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}")
        );
    }
}
