package com.farmshift.backendFarmShift.unit.farmingoperations;

import com.farmshift.backendFarmShift.dto.request.FlockImportRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet importFlock. Each UTCID is local to this sheet. */
@DisplayName("importFlock")
class ImportFlockUnitTest {
    private static final String VALID_REQUEST = "{\"programId\":1,\"name\":\"MÍA-DABACO TRỐNG\",\"gender\":\"MALE\",\"importDate\":\"2026-11-25\",\"ageAtImport\":3,\"quantity\":4000,\"avgWeight\":0.4,\"supplierId\":1,\"unitPrice\":2000,\"paymentStatus\":\"Trả sau\"}";

    @ParameterizedTest(name = "importFlock / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(FlockImportRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên đàn", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID03", "Tên đàn (151 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID07", "Ngày tuổi lúc nhập (above 365 days)", VIOLATION, "ageAtImport", "{\"ageAtImport\":366}"),
                Arguments.of("UTCID09", "Số lượng nhập (con) (zero)", VIOLATION, "quantity", "{\"quantity\":0}"),
                Arguments.of("UTCID11", "Trọng lượng TB(kg/con) (zero)", VIOLATION, "avgWeight", "{\"avgWeight\":0}"),
                Arguments.of("UTCID13", "Giá con giống (đ/con) (negative)", VIOLATION, "unitPrice", "{\"unitPrice\":-1}"),
                Arguments.of("UTCID14", "Giá con giống (đ/con)", VIOLATION, "unitPrice", "{\"unitPrice\":null}"),
                Arguments.of("UTCID15", "Thanh toán", ACCEPTED, "", "{\"paymentStatus\":\"Thanh toán hoàn tất\"}")
        );
    }
}
