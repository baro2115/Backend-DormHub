package com.dormhub.handoff.controller;

import com.dormhub.config.SecurityConfig;
import com.dormhub.controller.MaintenanceController;
import com.dormhub.entity.MaintenanceRequest;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.mapper.MaintenanceMapper;
import com.dormhub.service.MaintenanceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MaintenanceController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class MaintenanceControllerTest extends ControllerTestSupport {
    @MockitoBean MaintenanceService service;
    private static final String BODY = "{\"title\":\"Đèn hỏng\",\"description\":\"Đèn không sáng\",\"priority\":\"MEDIUM\",\"type\":\"LIGHTING\"}";

    @Test
    void studentCreatesReportWithAuthenticatedUser() throws Exception {
        MaintenanceRequest entity = MaintenanceRequest.builder().id(100L).student(TestData.student()).room(TestData.room())
                .title("Đèn hỏng").maintenanceStatus(MaintenanceStatus.PENDING).build();
        when(service.create(any(), eq(1L))).thenReturn(new MaintenanceMapper().toResponse(entity));
        mvc.perform(post("/api/v1/student/maintenance").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.roomId").value(30));
        verify(service).create(argThat(r -> r.getType() == MaintenanceType.LIGHTING), eq(1L));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"description\":\"Demo\",\"priority\":\"MEDIUM\",\"type\":\"LIGHTING\"}",
            "{\"title\":\"Demo\",\"priority\":\"MEDIUM\",\"type\":\"LIGHTING\"}",
            "{\"title\":\"Demo\",\"description\":\"Demo\",\"type\":\"LIGHTING\"}",
            "{\"title\":\"Demo\",\"description\":\"Demo\",\"priority\":\"MEDIUM\"}"})
    void missingRequiredFieldReturns400(String body) throws Exception {
        mvc.perform(post("/api/v1/student/maintenance").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(service);
    }

    @Test
    void studentCannotUpdateManagerStatusEndpoint() throws Exception {
        mvc.perform(patch("/api/v1/manager/maintenance/100/status").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void missingCsrfIsRejectedBeforeCreate() throws Exception {
        mvc.perform(post("/api/v1/student/maintenance").with(student()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void unoccupiedStudentReceivesBusinessErrorNotSuccess() throws Exception {
        when(service.create(any(), eq(1L))).thenThrow(new AppException(ErrorCode.STUDENT_NOT_IN_ANY_ROOM));
        mvc.perform(post("/api/v1/student/maintenance").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_NOT_IN_ANY_ROOM"));
    }
}
