package com.dormhub.handoff.controller;

import com.dormhub.config.SecurityConfig;
import com.dormhub.controller.AuthController;
import com.dormhub.dto.response.*;
import com.dormhub.entity.enums.*;
import com.dormhub.exception.*;
import com.dormhub.handoff.TestData;
import com.dormhub.service.*;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AuthControllerTest extends ControllerTestSupport {
    @MockitoBean AuthService authService;
    @MockitoBean SepayPaymentSyncService syncService;
    private static final String LOGIN = "{\"email\":\"unit1@example.invalid\",\"password\":\"synthetic-only\"}";

    @Test
    void loginReturnsUserAndHttpOnlyCookiesWithoutReturningTokensInJson() throws Exception {
        LoginResponse user = new LoginResponse(1L, "unit-1", "unit1@example.invalid", "Sinh viên kiểm thử", Role.STUDENT, UserStatus.ACTIVE);
        when(authService.login(any())).thenReturn(new LoginResult(user, "synthetic-access", "synthetic-refresh"));
        var response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist()).andReturn().getResponse();
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(c -> c.startsWith("access_token=") && c.contains("HttpOnly") && c.contains("Path=/")));
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(c -> c.startsWith("refresh_token=") && c.contains("HttpOnly") && c.contains("Path=/api/v1/auth")));
        verify(syncService).syncInBackground(1L); // mocked: no SePay request
    }

    @Test
    void invalidLoginBodyReturnsValidation400BeforeService() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"invalid\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.data.email").exists()).andExpect(jsonPath("$.data.password").exists());
        verifyNoInteractions(authService, syncService);
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void actualJwtFilterReadsCookieAndLoadsActiveEntityPrincipal() throws Exception {
        var user = TestData.user(1L, Role.STUDENT);
        when(jwtService.extractUsername("synthetic-access")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid("synthetic-access", user)).thenReturn(true);
        mvc.perform(get("/api/v1/auth/me").cookie(new Cookie("access_token", "synthetic-access")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(1))
                .andExpect(jsonPath("$.data.role").value("STUDENT"));
        verify(userRepository).findByEmail(user.getEmail());
    }

    // C11: real GlobalExceptionHandler is exercised through MVC, not called directly.
    @Test
    void businessExceptionKeepsItsHttpStatusAndCode() throws Exception {
        when(authService.login(any())).thenThrow(new AppException(ErrorCode.UNAUTHORIZED));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(authService);
    }

    @Test
    void integrityFailureReturns409WithoutSqlDetails() throws Exception {
        when(authService.login(any())).thenThrow(new DataIntegrityViolationException("unit-internal-marker"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DATA_CONFLICT"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("unit-internal-marker"))));
    }

    @Test
    void unexpectedFailureReturnsGeneric500WithoutInternalMessage() throws Exception {
        when(authService.login(any())).thenThrow(new IllegalStateException("unit-internal-marker"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("unit-internal-marker"))));
    }

    @Test
    void unknownResourceReturns404AfterAuthentication() throws Exception {
        mvc.perform(get("/api/v1/student/unit-missing-route").with(student()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
