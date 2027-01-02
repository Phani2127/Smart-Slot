package com.smartslot.security;

import com.smartslot.auth.controller.AuthController;
import com.smartslot.auth.dto.AuthResponse;
import com.smartslot.auth.repository.RefreshTokenRepository;
import com.smartslot.auth.service.AuthService;
import com.smartslot.config.AppProperties;
import com.smartslot.config.ClockConfig;
import com.smartslot.exception.GlobalExceptionHandler;
import com.smartslot.user.controller.UserController;
import com.smartslot.user.dto.UserResponse;
import com.smartslot.user.entity.Role;
import com.smartslot.user.service.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, UserController.class, AuthSecurityMockMvcTest.RbacProbeController.class})
@Import({
        SecurityConfig.class,
        JwtService.class,
        AuthCookieService.class,
        JwtAuthenticationFilter.class,
        InMemoryRateLimitStore.class,
        RateLimitFilter.class,
        OriginCsrfGuardFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        ClockConfig.class,
        AuthSecurityMockMvcTest.ProbeConfig.class
})
@EnableConfigurationProperties(AppProperties.class)
@ActiveProfiles("test")
class AuthSecurityMockMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;

    @TestConfiguration
    static class ProbeConfig {
        @RestController
        static class Probe extends RbacProbeController {
        }
    }

    @RestController
    static class RbacProbeController {
        @GetMapping("/api/admin/ping")
        String adminPing() { return "admin-ok"; }

        @GetMapping("/api/owner/ping")
        String ownerPing() { return "owner-ok"; }

        @GetMapping("/api/customer/ping")
        String customerPing() { return "customer-ok"; }
    }

    @Test
    void protectedEndpointReturns401JsonWithoutToken() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void registerValidationErrorsReturn400WithFieldDetails() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "fullName": "", "email": "not-an-email", "password": "123", "role": "CUSTOMER" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void validJwtAllowsAccessToOwnProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, "ananya@smartslot.local", "hash", Role.CUSTOMER, false, true);
        when(customUserDetailsService.loadUserById(userId)).thenReturn(principal);
        when(userService.getProfile(userId)).thenReturn(
                new UserResponse(userId, "ananya@smartslot.local", "Ananya Rao", null, Role.CUSTOMER, false, true, Instant.now())
        );

        String token = jwtService.generateAccessToken(userId, "ananya@smartslot.local", Role.CUSTOMER);
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ananya@smartslot.local"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void blockedUserJwtIsRejectedImmediatelyWith401() throws Exception {
        UUID userId = UUID.randomUUID();
        UserPrincipal blocked = new UserPrincipal(userId, "blocked@smartslot.local", "hash", Role.CUSTOMER, true, true);
        when(customUserDetailsService.loadUserById(userId)).thenReturn(blocked);

        String token = jwtService.generateAccessToken(userId, "blocked@smartslot.local", Role.CUSTOMER);
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void roleBasedEndpointsEnforceStrictAuthorization() throws Exception {
        UUID custId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        when(customUserDetailsService.loadUserById(custId))
                .thenReturn(new UserPrincipal(custId, "c@ss.local", "h", Role.CUSTOMER, false, true));
        when(customUserDetailsService.loadUserById(ownerId))
                .thenReturn(new UserPrincipal(ownerId, "o@ss.local", "h", Role.SHOP_OWNER, false, true));
        when(customUserDetailsService.loadUserById(adminId))
                .thenReturn(new UserPrincipal(adminId, "a@ss.local", "h", Role.ADMIN, false, true));

        String custToken = jwtService.generateAccessToken(custId, "c@ss.local", Role.CUSTOMER);
        String ownerToken = jwtService.generateAccessToken(ownerId, "o@ss.local", Role.SHOP_OWNER);
        String adminToken = jwtService.generateAccessToken(adminId, "a@ss.local", Role.ADMIN);

        // CUSTOMER allowed on /api/customer/**, denied on /api/owner/** and /api/admin/**
        mockMvc.perform(get("/api/customer/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/owner/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken))
                .andExpect(status().isForbidden());

        // SHOP_OWNER allowed on /api/owner/**, denied on /api/admin/**
        mockMvc.perform(get("/api/owner/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        // ADMIN allowed on /api/admin/**
        mockMvc.perform(get("/api/admin/ping").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void loginSetsHttpOnlyCookiesAndOmitsTokensFromJsonBody() throws Exception {
        UUID userId = UUID.randomUUID();
        UserResponse user = new UserResponse(userId, "ananya@smartslot.local", "Ananya Rao", null,
                Role.CUSTOMER, false, true, Instant.now());
        when(authService.login(any(), any(), any())).thenReturn(
                AuthResponse.bearer("access-jwt-secret", "refresh-opaque-secret", 900, user)
        );

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "email": "ananya@smartslot.local", "password": "Password@123" }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        hasItem(containsString("smartslot_access_token=access-jwt-secret"))))
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        hasItem(containsString("smartslot_refresh_token=refresh-opaque-secret"))))
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        everyItem(containsString("HttpOnly"))))
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        everyItem(containsString("SameSite=Lax"))))
                .andExpect(jsonPath("$.tokenType").value("Cookie"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.user.email").value("ananya@smartslot.local"));
    }

    @Test
    void revokedSessionJwtIsRejectedImmediately() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        when(refreshTokenRepository.existsByIdAndRevokedAtIsNullAndExpiresAtAfter(any(UUID.class), any(Instant.class)))
                .thenReturn(false);

        String token = jwtService.generateAccessToken(userId, "ananya@smartslot.local", Role.CUSTOMER, sessionId);
        mockMvc.perform(get("/api/users/me")
                        .cookie(new Cookie(AuthCookieService.ACCESS_COOKIE_NAME, token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validHttpOnlyCookieJwtAllowsAccessToOwnProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, "ananya@smartslot.local", "hash", Role.CUSTOMER, false, true);
        when(refreshTokenRepository.existsByIdAndRevokedAtIsNullAndExpiresAtAfter(any(UUID.class), any(Instant.class)))
                .thenReturn(true);
        when(customUserDetailsService.loadUserById(userId)).thenReturn(principal);
        when(userService.getProfile(userId)).thenReturn(
                new UserResponse(userId, "ananya@smartslot.local", "Ananya Rao", null, Role.CUSTOMER, false, true, Instant.now())
        );

        String token = jwtService.generateAccessToken(userId, "ananya@smartslot.local", Role.CUSTOMER, sessionId);
        mockMvc.perform(get("/api/users/me")
                        .cookie(new Cookie(AuthCookieService.ACCESS_COOKIE_NAME, token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ananya@smartslot.local"));
    }
}
