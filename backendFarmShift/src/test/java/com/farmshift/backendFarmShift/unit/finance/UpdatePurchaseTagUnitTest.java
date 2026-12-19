package com.farmshift.backendFarmShift.unit.finance;

import com.farmshift.backendFarmShift.dto.request.PurchaseTagRequest;
import com.farmshift.backendFarmShift.unit.RequestContract;
import com.farmshift.backendFarmShift.unit.RequestContract.Outcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.*;

/** Report 5.1, sheet updatePurchaseTag. Each UTCID is local to this sheet. */
@DisplayName("updatePurchaseTag")
class UpdatePurchaseTagUnitTest {
    private static final String VALID_REQUEST = "{\"name\":\"Cám gà thịt\",\"color\":\"#019788\",\"description\":null}";

    @ParameterizedTest(name = "updatePurchaseTag / {0} — {1}")
    @MethodSource("scenarios")
    void requestValidation(String id, String description, Outcome outcome, String property, String changes)
            throws Exception {
        RequestContract.check(PurchaseTagRequest.class, VALID_REQUEST, changes, outcome, property);
    }

    private static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("UTCID01", "dữ liệu hợp lệ", ACCEPTED, "", "{}"),
                Arguments.of("UTCID02", "Tên thẻ Tag, Màu sắc nhận diện (3 hex digits)", ACCEPTED, "", "{\"name\":\"ab\",\"color\":\"#abc\"}"),
                Arguments.of("UTCID03", "Tên thẻ Tag (100 characters)", ACCEPTED, "", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID04", "Tên thẻ Tag (101 characters)", VIOLATION, "name", "{\"name\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}"),
                Arguments.of("UTCID06", "Tên thẻ Tag (blank)", VIOLATION, "name", "{\"name\":null}"),
                Arguments.of("UTCID08", "Màu sắc nhận diện (blank)", VIOLATION, "color", "{\"color\":null}"),
                Arguments.of("UTCID05", "backend accepts a nonblank one-character name", ACCEPTED, "", "{\"name\": \"a\"}"),
                Arguments.of("UTCID09", "backend accepts a nonblank color name", ACCEPTED, "", "{\"color\": \"red\"}")
        );
    }
}
