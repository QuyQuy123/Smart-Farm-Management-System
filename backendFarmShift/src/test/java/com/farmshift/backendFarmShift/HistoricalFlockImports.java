package com.farmshift.backendFarmShift;

import com.farmshift.backendFarmShift.service.FlockService;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.Callable;

/** Builds historical API fixtures at their original business date without disabling production validation. */
final class HistoricalFlockImports {
    static <T> T onDate(FlockService service, LocalDate date, Callable<T> request) throws Exception {
        Object previous = ReflectionTestUtils.getField(service, "importClock");
        ZoneId zone = ZoneId.of("Asia/Bangkok");
        ReflectionTestUtils.setField(service, "importClock", Clock.fixed(date.atStartOfDay(zone).toInstant(), zone));
        try { return request.call(); }
        finally { ReflectionTestUtils.setField(service, "importClock", previous); }
    }
}
