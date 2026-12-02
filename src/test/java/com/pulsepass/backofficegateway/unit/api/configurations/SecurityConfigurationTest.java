package com.pulsepass.backofficegateway.unit.api.configurations;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsepass.backofficegateway.api.configurations.CorsConfiguration;
import com.pulsepass.backofficegateway.api.configurations.SecurityConfiguration;
import com.pulsepass.backofficegateway.api.controllers.EventController;
import com.pulsepass.backofficegateway.api.controllers.OnboardingController;
import com.pulsepass.backofficegateway.api.controllers.OrganizationController;
import com.pulsepass.backofficegateway.api.exceptions.GlobalExceptionHandler;
import com.pulsepass.backofficegateway.api.exceptions.SecurityErrorHandler;
import com.pulsepass.backofficegateway.common.TokenTools;
import com.pulsepass.backofficegateway.infrastructure.proxies.eventservice.EventServiceProxy;
import com.pulsepass.backofficegateway.infrastructure.proxies.onboardingservice.OnboardingServiceProxy;
import com.pulsepass.backofficegateway.infrastructure.proxies.organizationservice.OrganizationServiceProxy;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest({OnboardingController.class, OrganizationController.class, EventController.class})
@Import({SecurityConfiguration.class, SecurityErrorHandler.class, GlobalExceptionHandler.class,
        CorsConfiguration.class})
@TestPropertySource(
        locations = "classpath:security-test.properties",
        properties = {
                "app.cors.allowed-origin=http://localhost:3000",
                "spring.messages.basename=messages",
                "spring.messages.fallback-to-system-locale=false"
        }
)
class SecurityConfigurationTest {

    private static final String ISSUER = "http://pulse-pass-keycloak:8080/realms/pulse-pass";

    @Autowired
    private MockMvc mockMvc;

    @Value("${app.security.jwt.public-key}")
    private String publicKey;

    @MockitoBean
    private OnboardingServiceProxy onboardingServiceProxy;

    @MockitoBean
    private OrganizationServiceProxy organizationServiceProxy;

    @MockitoBean
    private EventServiceProxy eventServiceProxy;

    @BeforeEach
    void setUp() {
        when(onboardingServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200).body("{}".getBytes()));
        when(organizationServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200).body("{}".getBytes()));
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200).body("{}".getBytes()));
        when(onboardingServiceProxy.createSession(any(), any()))
                .thenReturn(ResponseEntity.noContent().build());
        when(onboardingServiceProxy.refreshSession(any(), any()))
                .thenReturn(ResponseEntity.noContent().build());
        when(onboardingServiceProxy.deleteSession(any(), any(), any()))
                .thenReturn(ResponseEntity.noContent().build());
    }

    private String token(String issuer, Instant expiresAt, String role) {
        return TokenTools.sign(issuer, Instant.now().minusSeconds(600), expiresAt, Map.of(
                "sub", "user",
                "realm_access", Map.of("roles", List.of(role))
        ));
    }

    private RequestPostProcessor csrfToken() {
        return request -> {
            List<Cookie> cookies = new ArrayList<>();
            if (request.getCookies() != null) {
                cookies.addAll(List.of(request.getCookies()));
            }
            cookies.add(new Cookie("XSRF-TOKEN", "csrf-value"));
            request.setCookies(cookies.toArray(new Cookie[0]));
            request.addHeader("X-XSRF-TOKEN", "csrf-value");
            return request;
        };
    }

    private Cookie accessCookie(String token) {
        return new Cookie("pulsepass_access_token", token);
    }

    private Cookie refreshCookie() {
        return new Cookie("pulsepass_refresh_token", "refresh-secret");
    }

    private String tampered(String token) {
        return token.substring(0, token.lastIndexOf('.') + 1) + "invalidsignature";
    }

    @Test
    void filterChain_publicLegalPersonsWithoutToken_passes() throws Exception {
        mockMvc.perform(post("/legal_persons").with(this.csrfToken()).content("{}")).andExpect(status().isOk());
    }

    @Test
    void filterChain_publicLoginWithoutToken_passes() throws Exception {
        mockMvc.perform(post("/auth/login").with(this.csrfToken()).content("{}")).andExpect(status().isNoContent());
    }

    @Test
    void filterChain_publicRefreshWithoutToken_passes() throws Exception {
        mockMvc.perform(post("/auth/refresh")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .content("{}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_publicLegalPersonsWithExpiredToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().minusSeconds(300), "organizer");

        mockMvc.perform(post("/legal_persons").with(this.csrfToken()).cookie(this.accessCookie(token)).content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_publicLegalPersonsWithTamperedToken_passes() throws Exception {
        String token = this.tampered(token(ISSUER, Instant.now().plusSeconds(300), "organizer"));

        mockMvc.perform(post("/legal_persons").with(this.csrfToken()).cookie(this.accessCookie(token)).content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_publicLoginWithExpiredToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().minusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/login").with(this.csrfToken()).cookie(this.accessCookie(token)).content("{}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_publicLoginWithTamperedToken_passes() throws Exception {
        String token = this.tampered(token(ISSUER, Instant.now().plusSeconds(300), "organizer"));

        mockMvc.perform(post("/auth/login").with(this.csrfToken()).cookie(this.accessCookie(token)).content("{}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_publicRefreshWithExpiredToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().minusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/refresh")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .cookie(this.accessCookie(token))
                .content("{}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_publicRefreshWithTamperedToken_passes() throws Exception {
        String token = this.tampered(token(ISSUER, Instant.now().plusSeconds(300), "organizer"));

        mockMvc.perform(post("/auth/refresh")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .cookie(this.accessCookie(token))
                .content("{}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_healthWithoutToken_isNotRejectedBySecurity() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
    }

    @Test
    void filterChain_preflightWithoutToken_passes() throws Exception {
        mockMvc.perform(options("/auth/logout")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    void filterChain_protectedWithoutToken_returns401Gen00401() throws Exception {
        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.code").value("GEN00401"))
                .andExpect(jsonPath("$.message").value("Authentication is required to access this resource."))
                .andExpect(jsonPath("$.extra_fields").isEmpty());
    }

    @Test
    void filterChain_protectedWithoutTokenInPortuguese_returnsTranslatedMessage() throws Exception {
        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("É preciso estar autenticado para acessar este recurso."));
    }

    @Test
    void filterChain_malformedToken_returns401Gen00401() throws Exception {
        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie("not-a-jwt")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_expiredToken_returns401Gen00401() throws Exception {
        String token = token(ISSUER, Instant.now().minusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_wrongIssuer_returns401Gen00401() throws Exception {
        String token = token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_signatureFromOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_buyerTokenOnRoleProtectedRoute_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/unknown")
                        .cookie(this.accessCookie(token))
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.code").value("GEN00403"))
                .andExpect(jsonPath("$.message").value("You do not have permission to access this resource."));
    }

    @Test
    void filterChain_tokenWithoutRealmAccessOnRoleProtectedRoute_returns403Gen00403() throws Exception {
        String token = TokenTools.sign(ISSUER, Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("sub", "user"));

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_tokenWithEmptyRolesOnRoleProtectedRoute_returns403Gen00403() throws Exception {
        String token = TokenTools.sign(ISSUER, Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("sub", "user", "realm_access", Map.of("roles", List.of())));

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_logoutWithBuyerToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(post("/auth/logout")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .cookie(this.accessCookie(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_logoutWithTokenWithoutRoles_passes() throws Exception {
        String token = TokenTools.sign(ISSUER, Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("sub", "user"));

        mockMvc.perform(post("/auth/logout")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .cookie(this.accessCookie(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_organizerToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void filterChain_adminToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void filterChain_tokenWithBothRoles_passes() throws Exception {
        String token = TokenTools.sign(ISSUER, Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("sub", "user", "realm_access", Map.of("roles", List.of("organizer", "admin"))));

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void filterChain_logoutWithOrganizerToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/logout")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .cookie(this.accessCookie(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_logoutWithAdminToken_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(post("/auth/logout")
                .with(this.csrfToken())
                .cookie(this.refreshCookie())
                .cookie(this.accessCookie(token)))
                .andExpect(status().isNoContent());
    }

    @Test
    void filterChain_hmacTokenSignedWithPublicKeyBytes_returns401Gen00401() throws Exception {
        String token = TokenTools.signHmac(Base64.getDecoder().decode(this.publicKey), ISSUER,
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("realm_access", Map.of("roles", List.of("organizer"))));

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_hmacTokenSignedWithPublicKeyText_returns401Gen00401() throws Exception {
        String token = TokenTools.signHmac(this.publicKey.getBytes(), ISSUER,
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("realm_access", Map.of("roles", List.of("organizer"))));

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_algNoneToken_returns401Gen00401() throws Exception {
        String token = TokenTools.unsigned(ISSUER, Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("realm_access", Map.of("roles", List.of("organizer"))));

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_preflightFromNotAllowedOrigin_hasNoAllowOriginHeader() throws Exception {
        mockMvc.perform(options("/auth/logout")
                        .header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void filterChain_preflightWithCsrfHeader_allowsCredentials() throws Exception {
        mockMvc.perform(options("/auth/logout")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "x-xsrf-token, content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Allow-Headers", "x-xsrf-token, content-type"));
    }

    @Test
    void filterChain_authorizationHeaderWithValidToken_returns401Gen00401() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/logout").with(this.csrfToken()).cookie(this.refreshCookie())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_postWithoutCsrfToken_returns403Gen00403() throws Exception {
        mockMvc.perform(post("/legal_persons").content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_createEventWithoutCsrfToken_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(post("/organizations/organization-key/events").cookie(this.accessCookie(token)).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_updateEventWithoutCsrfToken_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(put("/organizations/organization-key/events/event-key")
                .cookie(this.accessCookie(token))
                .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_loginWithoutCsrfToken_returns403Gen00403() throws Exception {
        mockMvc.perform(post("/auth/login").content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_logoutWithValidCookieButWithoutCsrfToken_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(post("/auth/logout").cookie(this.accessCookie(token), this.refreshCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_publicGetWithoutCookies_returnsReadableXsrfCookie() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false));
    }

    @Test
    void filterChain_unauthenticatedGet_returns401WithXsrfCookie() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().exists("XSRF-TOKEN"));
    }

    @Test
    void filterChain_postWithCsrfCookieAndHeader_passes() throws Exception {
        mockMvc.perform(post("/legal_persons")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_meWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_meWithBuyerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/auth/me").cookie(this.accessCookie(token))).andExpect(status().isOk());
    }

    @Test
    void filterChain_meWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/auth/me").cookie(this.accessCookie(token))).andExpect(status().isOk());
    }

    @Test
    void filterChain_buyerCookieOnRoleProtectedRoute_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_unknownRouteWithOrganizerToken_returns404Gen00404() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/unknown").cookie(this.accessCookie(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GEN00404"));
    }

    @Test
    void filterChain_organizationsWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/organizations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_organizationsWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/organizations").cookie(this.accessCookie(token))).andExpect(status().isOk());
    }

    @Test
    void filterChain_organizationsWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_organizationsWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_personReadWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/persons/p-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_personReadWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token))).andExpect(status().isOk());
    }

    @Test
    void filterChain_personReadWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalOrganizationsWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/internal/organizations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalOrganizationsWithAdminCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token))).andExpect(status().isOk());
    }

    @Test
    void filterChain_internalOrganizationsWithOrganizerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalOrganizationsWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalPersonWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/internal/persons/p-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalPersonWithAdminCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_internalPersonWithOrganizerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalPersonWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_collaboratorsReadWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/legal_persons/lp-1/collaborators"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_collaboratorsReadWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_collaboratorsReadWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_collaboratorsReadWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalCollaboratorsWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalCollaboratorsWithAdminCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_internalCollaboratorsWithOrganizerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalOrganizationsWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "admin"));

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalOrganizationsWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "admin");

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalOrganizationsWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("admin"))));

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalOrganizationsWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/internal/organizations").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalPersonWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "admin"));

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalPersonWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "admin");

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalPersonWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("admin"))));

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalPersonWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/internal/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_personReadWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_personReadWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_personReadWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_personReadWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_personReadWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/persons/p-1").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_collaboratorsReadWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_collaboratorsReadWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_collaboratorsReadWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_collaboratorsReadWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(get("/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalCollaboratorsWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "admin"));

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalCollaboratorsWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "admin");

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalCollaboratorsWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("admin"))));

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalCollaboratorsWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "admin");

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_internalCollaboratorsWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(get("/internal/legal_persons/lp-1/collaborators").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalPostWithOrganizerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");

        mockMvc.perform(post("/internal/organizations").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_internalPostWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");

        mockMvc.perform(post("/internal/organizations").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_statesListWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/states"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_statesListWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_statesListWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_statesListWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_statesListWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_statesListWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_statesListWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_statesListWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/states").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_stateCitiesListWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/states/s-1/cities"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_stateCitiesListWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_stateCitiesListWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_stateCitiesListWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_stateCitiesListWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_stateCitiesListWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_stateCitiesListWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_stateCitiesListWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/states/s-1/cities").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventCreateWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventCreateWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_eventCreateWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventCreateWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventCreateWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventCreateWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventCreateWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventCreateWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(post("/organizations/o-1/events").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventUpdateWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventUpdateWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_eventUpdateWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventUpdateWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventUpdateWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventUpdateWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventUpdateWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventUpdateWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(put("/organizations/o-1/events/e-1").with(this.csrfToken()).cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventReadWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/organizations/o-1/events/e-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventReadWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_eventReadWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventReadWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventReadWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventReadWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventReadWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventReadWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/organizations/o-1/events/e-1").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventsListWithoutCookie_returns401Gen00401() throws Exception {
        mockMvc.perform(get("/organizations/o-1/events"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventsListWithOrganizerCookie_passes() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isOk());
    }

    @Test
    void filterChain_eventsListWithAdminCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "admin");
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventsListWithBuyerCookie_returns403Gen00403() throws Exception {
        String token = token(ISSUER, Instant.now().plusSeconds(300), "buyer");
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));
    }

    @Test
    void filterChain_eventsListWithTamperedCookie_returns401Gen00401() throws Exception {
        String token = this.tampered(this.token(ISSUER, Instant.now().plusSeconds(300), "organizer"));
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventsListWithExpiredCookie_returns401Gen00401() throws Exception {
        String token = this.token(ISSUER, Instant.now().minusSeconds(300), "organizer");
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventsListWithCookieSignedByOtherKey_returns401Gen00401() throws Exception {
        String token = TokenTools.sign(TokenTools.otherPrivateKey(), ISSUER, Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(300), Map.of("realm_access", Map.of("roles", List.of("organizer"))));
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }

    @Test
    void filterChain_eventsListWithWrongIssuerCookie_returns401Gen00401() throws Exception {
        String token = this.token("http://other.example/realms/pulse-pass", Instant.now().plusSeconds(300), "organizer");
        mockMvc.perform(get("/organizations/o-1/events").cookie(this.accessCookie(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));
    }
}
