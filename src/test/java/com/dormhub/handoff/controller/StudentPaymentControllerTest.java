package com.dormhub.handoff.controller;

import com.dormhub.config.SecurityConfig;
import com.dormhub.controller.StudentPaymentController;
import com.dormhub.dto.response.StudentPaymentResponse;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.service.*;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(StudentPaymentController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class StudentPaymentControllerTest extends ControllerTestSupport {
    @MockitoBean PaymentService service;
    @MockitoBean SepayPaymentSyncService syncService;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void newPaymentIs201ButReuseIs200(boolean created) throws Exception {
        var dto = new StudentPaymentResponse(80L, 60L, InvoiceType.ROOM_FEE, PaymentStatus.PENDING,
                InvoiceStatus.UNPAID, new BigDecimal("1200000"), "VND", "DHUNIT00000001",
                "ACB", "DEMOONLY", "https://example.invalid/qr", Instant.now(), Instant.now().plusSeconds(600), null, false);
        when(service.initiate(eq(60L), any())).thenReturn(new PaymentService.InitiationResult(dto, created));
        var response = mvc.perform(post("/api/v1/student/invoices/60/payments").with(student()).with(csrf()))
                .andExpect(status().is(created ? 201 : 200)).andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.paymentId").value(80)).andExpect(jsonPath("$.data.expectedAmount").value(1200000));
        if (created) response.andExpect(header().string("Location", "/api/v1/student/payments/80"));
        verify(service).initiate(eq(60L), argThat(u -> u.getId().equals(1L)));
        verifyNoInteractions(syncService);
    }

    @Test
    void missingCsrfCannotCreatePayment() throws Exception {
        mvc.perform(post("/api/v1/student/invoices/60/payments").with(student())).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void managerCannotCreateStudentPayment() throws Exception {
        mvc.perform(post("/api/v1/student/invoices/60/payments").with(manager()).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void paidInvoiceReturns409() throws Exception {
        when(service.initiate(eq(60L), any())).thenThrow(new AppException(ErrorCode.PAYMENT_CONFLICT));
        mvc.perform(post("/api/v1/student/invoices/60/payments").with(student()).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_CONFLICT"));
    }

    @Test
    void foreignInvoiceIsHiddenWith404() throws Exception {
        when(service.initiate(eq(60L), any())).thenThrow(new AppException(ErrorCode.BILLING_NOT_FOUND));
        mvc.perform(post("/api/v1/student/invoices/60/payments").with(student()).with(csrf()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BILLING_NOT_FOUND"));
    }
}
