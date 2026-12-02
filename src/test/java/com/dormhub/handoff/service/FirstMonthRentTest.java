package com.dormhub.handoff.service;

import com.dormhub.service.InvoiceService;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FirstMonthRentTest {
    @ParameterizedTest
    @CsvSource({"2026-04-01,1200000,1200000", "2026-04-16,1200000,600000",
            "2026-04-30,1200000,40000", "2024-02-29,290000,10000",
            "2026-02-28,280000,10000", "2026-01-31,1000000,32258"})
    void proratesActualDaysIncludingStartAndHandlesLeapYear(String date, String rent, String expected) {
        BigDecimal result = InvoiceService.calculateFirstMonthRent(new BigDecimal(rent), LocalDate.parse(date));
        assertEquals(0, new BigDecimal(expected).compareTo(result));
    }
}
