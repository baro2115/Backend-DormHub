package com.dormhub.handoff.controller;

import com.dormhub.entity.enums.Role;
import com.dormhub.handoff.TestData;
import com.dormhub.repository.UserRepository;
import com.dormhub.security.JwtService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

@TestPropertySource(properties = {
        "spring.config.import=", "spring.main.lazy-initialization=false",
        "DB_URL=jdbc:postgresql://127.0.0.1:1/not_used", "DB_USERNAME=unused", "DB_PASSWORD=unused",
        "springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false",
        "dormhub.jwt.cookie-secure=false", "dormhub.sepay.transactions.enabled=false"
})
abstract class ControllerTestSupport {
    @Autowired MockMvc mvc;
    @MockitoBean JwtService jwtService;
    @MockitoBean UserRepository userRepository;

    static RequestPostProcessor student() { return role(Role.STUDENT); }
    static RequestPostProcessor manager() { return role(Role.MANAGER); }

    private static RequestPostProcessor role(Role role) {
        // Real SecurityFilterChain is retained. Principal must be the application's Entity User.
        return authentication(new UsernamePasswordAuthenticationToken(TestData.user(1L, role), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }
}
