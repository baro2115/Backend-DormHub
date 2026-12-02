package com.dormhub.handoff.service;

import com.dormhub.entity.MeterReading;
import com.dormhub.entity.enums.ReadingStatus;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.service.RoomMonthlyChargeCalculator;
import java.math.BigDecimal;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class RoomMonthlyChargeCalculatorTest {
    private final RoomMonthlyChargeCalculator calculator = new RoomMonthlyChargeCalculator();

    @Test
    void confirmedReadingUsesSnapshotPricesAndAddsBothAmounts() {
        // Arrange
        MeterReading reading = TestData.reading();
        // Act
        var result = calculator.calculate(30L, YearMonth.of(2026, 10), reading);
        // Assert
        assertEquals(0, new BigDecimal("70000").compareTo(result.getElectricityAmount()));
        assertEquals(0, new BigDecimal("60000").compareTo(result.getWaterAmount()));
        assertEquals(0, new BigDecimal("130000").compareTo(result.getTotalAmount()));
        assertEquals(new BigDecimal("100"), reading.getElectricityOld(), "Calculator must not edit reading");
    }

    @ParameterizedTest
    @ValueSource(strings = {"reading", "month", "room"})
    void missingInputIsRejected(String missing) {
        AppException error = assertThrows(AppException.class, () -> calculator.calculate(
                missing.equals("room") ? null : 30L,
                missing.equals("month") ? null : YearMonth.of(2026, 10),
                missing.equals("reading") ? null : TestData.reading()));
        assertEquals(ErrorCode.BILLING_CONFLICT, error.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "electricOldNull", "electricNewNull", "waterOldNull", "waterNewNull",
            "electricNegative", "waterNegative", "electricBackwards", "waterBackwards",
            "electricPriceNull", "electricPriceZero", "electricPriceNegative",
            "waterPriceNull", "waterPriceZero", "waterPriceNegative"})
    void invalidReadingCannotProduceAnAmount(String invalid) {
        MeterReading reading = TestData.reading();
        switch (invalid) {
            case "draft" -> reading.setStatus(ReadingStatus.DRAFT);
            case "electricOldNull" -> reading.setElectricityOld(null);
            case "electricNewNull" -> reading.setElectricityNew(null);
            case "waterOldNull" -> reading.setWaterOld(null);
            case "waterNewNull" -> reading.setWaterNew(null);
            case "electricNegative" -> reading.setElectricityOld(BigDecimal.ONE.negate());
            case "waterNegative" -> reading.setWaterOld(BigDecimal.ONE.negate());
            case "electricBackwards" -> reading.setElectricityNew(new BigDecimal("99"));
            case "waterBackwards" -> reading.setWaterNew(new BigDecimal("9"));
            case "electricPriceNull" -> reading.setElectricityPrice(null);
            case "electricPriceZero" -> reading.setElectricityPrice(BigDecimal.ZERO);
            case "electricPriceNegative" -> reading.setElectricityPrice(BigDecimal.ONE.negate());
            case "waterPriceNull" -> reading.setWaterPrice(null);
            case "waterPriceZero" -> reading.setWaterPrice(BigDecimal.ZERO);
            case "waterPriceNegative" -> reading.setWaterPrice(BigDecimal.ONE.negate());
            default -> throw new AssertionError(invalid);
        }
        AppException error = assertThrows(AppException.class,
                () -> calculator.calculate(30L, YearMonth.of(2026, 10), reading));
        assertEquals(ErrorCode.BILLING_CONFLICT, error.getErrorCode());
    }

    @Test
    void roundsEachAmountHalfUpBeforeAddingAndAllowsZeroConsumption() {
        MeterReading reading = TestData.reading();
        reading.setElectricityNew(new BigDecimal("100.5"));
        reading.setElectricityPrice(BigDecimal.ONE);
        reading.setWaterNew(reading.getWaterOld());
        var result = calculator.calculate(30L, YearMonth.of(2026, 10), reading);
        assertEquals(BigDecimal.ONE, result.getElectricityAmount());
        assertEquals(BigDecimal.ZERO, result.getWaterAmount());
        assertEquals(BigDecimal.ONE, result.getTotalAmount());
    }
}
