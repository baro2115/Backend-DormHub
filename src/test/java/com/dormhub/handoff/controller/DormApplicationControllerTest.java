package com.dormhub.handoff.controller;

import com.dormhub.config.SecurityConfig;
import com.dormhub.controller.DormApplicationController;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.mapper.DormApplicationMapper;
import com.dormhub.service.DormApplicationService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DormApplicationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class DormApplicationControllerTest extends ControllerTestSupport {
    @MockitoBean DormApplicationService service;
    private static final String BODY = "{\"roomId\":30,\"note\":\"Demo\",\"contractAccepted\":true}";

    @Test
    void studentSubmitsWithItsOwnPrincipalAndReceives201() throws Exception {
        when(service.submit(eq(1L), any())).thenReturn(new DormApplicationMapper().toResponse(TestData.application(), null, null));
        mvc.perform(post("/api/v1/student/dorm-applications").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.requestedRoomId").value(30));
        verify(service).submit(eq(1L), argThat(r -> r.getRoomId().equals(30L) && Boolean.TRUE.equals(r.getContractAccepted())));
    }

    @Test
    void protectedMutationNeedsCsrfEvenWithStudentRole() throws Exception {
        mvc.perform(post("/api/v1/student/dorm-applications").with(student())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void managerCannotUseStudentEndpointEvenWithCsrf() throws Exception {
        mvc.perform(post("/api/v1/student/dorm-applications").with(manager()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void anonymousRequestWithCsrfStillNeedsLogin() throws Exception {
        mvc.perform(post("/api/v1/student/dorm-applications").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void invalidRoomIdReturns400BeforeService() throws Exception {
        mvc.perform(post("/api/v1/student/dorm-applications").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roomId\":0,\"contractAccepted\":true}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(service);
    }

    @Test
    void serviceConflictIsNotReturnedAsSuccess() throws Exception {
        when(service.submit(eq(1L), any())).thenThrow(new AppException(ErrorCode.DORM_APPLICATION_ALREADY_ACTIVE));
        mvc.perform(post("/api/v1/student/dorm-applications").with(student()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DORM_APPLICATION_ALREADY_ACTIVE"));
    }
}
