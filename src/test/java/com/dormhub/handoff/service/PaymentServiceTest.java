package com.dormhub.handoff.service;

import com.dormhub.config.PaymentQrProperties;
import com.dormhub.entity.*;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.repository.*;
import com.dormhub.service.PaymentService;
import com.dormhub.util.VietQrUrlBuilder;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {
    @Mock InvoiceRepository invoices;
    @Mock PaymentRepository payments;
    @Mock RoomAssignmentRepository assignments;
    @Spy PaymentQrProperties properties = new PaymentQrProperties("ACB", "DEMOONLY", "DH", 12, "ALPHANUMERIC", 15, "compact");
    @Spy VietQrUrlBuilder qr = new VietQrUrlBuilder(properties);
    @InjectMocks PaymentService service;

    private Invoice allowInvoice() {
        Invoice invoice = TestData.invoice();
        when(invoices.findByIdForUpdate(60L)).thenReturn(Optional.of(invoice));
        return invoice;
    }

    @Test
    void createsPendingPaymentUsingAmountFromInvoice() {
        Invoice invoice = allowInvoice();
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(call -> {
            Payment p = call.getArgument(0); p.setPaymentId(80L); return p;
        });
        var result = service.initiate(60L, TestData.user(1L, Role.STUDENT));
        assertTrue(result.isCreated());
        assertEquals(60L, result.getPayment().getInvoiceId());
        assertEquals(PaymentStatus.PENDING, result.getPayment().getPaymentStatus());
        assertEquals(0, invoice.getTotalAmount().compareTo(result.getPayment().getExpectedAmount()));
        assertTrue(result.getPayment().getVietQrUrl().contains("DEMOONLY"));
        assertEquals(InvoiceStatus.UNPAID, invoice.getStatus(), "Showing QR is not payment success");
    }

    @Test
    void reusesOneUnexpiredPendingPaymentWithoutInsert() {
        Invoice invoice = allowInvoice();
        Payment existing = new Payment(invoice, "DHUNIT00000001", invoice.getTotalAmount(),
                "ACB", "DEMOONLY", Instant.now().plusSeconds(600));
        existing.setPaymentId(81L);
        when(payments.findAllByInvoice_InvoiceIdOrderByCreatedAtDesc(60L)).thenReturn(List.of(existing));
        var result = service.initiate(60L, TestData.user(1L, Role.STUDENT));
        assertFalse(result.isCreated());
        assertEquals(81L, result.getPayment().getPaymentId());
        verify(payments, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = InvoiceStatus.class, names = {"PAID", "CANCELLED"})
    void refusesAnInvoiceThatCannotBePaid(InvoiceStatus status) {
        allowInvoice().setStatus(status);
        AppException error = assertThrows(AppException.class,
                () -> service.initiate(60L, TestData.user(1L, Role.STUDENT)));
        assertEquals(ErrorCode.PAYMENT_CONFLICT, error.getErrorCode());
        verifyNoInteractions(payments);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1", "100.5"})
    void refusesMissingNonpositiveOrFractionalDong(String amount) {
        allowInvoice().setTotalAmount(amount == null ? null : new BigDecimal(amount));
        AppException error = assertThrows(AppException.class,
                () -> service.initiate(60L, TestData.user(1L, Role.STUDENT)));
        assertEquals(ErrorCode.PAYMENT_INVALID_AMOUNT, error.getErrorCode());
        verifyNoInteractions(payments);
    }

    @Test
    void hidesAnotherStudentsContractInvoice() {
        allowInvoice();
        AppException error = assertThrows(AppException.class,
                () -> service.initiate(60L, TestData.user(2L, Role.STUDENT)));
        assertEquals(ErrorCode.BILLING_NOT_FOUND, error.getErrorCode());
        verifyNoInteractions(payments);
    }

    @Test
    void utilityRequiresActualOccupancyForTheBillingPeriod() {
        Invoice invoice = allowInvoice();
        invoice.setInvoiceType(InvoiceType.UTILITY);
        invoice.setContract(null); invoice.setRoom(TestData.room());
        AppException error = assertThrows(AppException.class,
                () -> service.initiate(60L, TestData.user(1L, Role.STUDENT)));
        assertEquals(ErrorCode.BILLING_NOT_FOUND, error.getErrorCode());
        verify(assignments).hasActualOccupancyOverlappingMonth(30L, 1L,
                LocalDate.of(2026, 11, 1).atStartOfDay(), LocalDate.of(2026, 12, 1).atStartOfDay());
        verifyNoInteractions(payments);
    }

    @Test
    void expiredDepositCannotStartNewPayment() {
        Invoice invoice = allowInvoice(); invoice.setInvoiceType(InvoiceType.DEPOSIT);
        invoice.setDueDate(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusMinutes(1));
        AppException error = assertThrows(AppException.class,
                () -> service.initiate(60L, TestData.user(1L, Role.STUDENT)));
        assertEquals(ErrorCode.PAYMENT_CONFLICT, error.getErrorCode());
        verifyNoInteractions(payments);
    }

    @Test
    void anonymousCallerCannotReachInvoiceRepository() {
        AppException error = assertThrows(AppException.class, () -> service.initiate(60L, null));
        assertEquals(ErrorCode.UNAUTHORIZED, error.getErrorCode());
        verifyNoInteractions(invoices, payments);
    }
}
