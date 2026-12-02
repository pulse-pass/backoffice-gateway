package com.pulsepass.backofficegateway.unit.api.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsepass.backofficegateway.api.configurations.SecurityConfiguration;
import com.pulsepass.backofficegateway.api.controllers.EventController;
import com.pulsepass.backofficegateway.api.exceptions.GlobalExceptionHandler;
import com.pulsepass.backofficegateway.api.exceptions.SecurityErrorHandler;
import com.pulsepass.backofficegateway.common.TokenTools;
import com.pulsepass.backofficegateway.infrastructure.proxies.ServiceRequestException;
import com.pulsepass.backofficegateway.infrastructure.proxies.eventservice.EventServiceProxy;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(EventController.class)
@Import({GlobalExceptionHandler.class, SecurityConfiguration.class, SecurityErrorHandler.class})
@TestPropertySource(
        locations = "classpath:security-test.properties",
        properties = {
                "spring.messages.basename=messages",
                "spring.messages.fallback-to-system-locale=false"
        }
)
class EventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EventServiceProxy eventServiceProxy;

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

    private Cookie accessCookie(String role) {
        String token = TokenTools.sign(
                "http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(600),
                Instant.now().plusSeconds(300),
                Map.of("sub", "user", "person_key", "p1", "legal_person_key", "lp1",
                        "realm_access", Map.of("roles", List.of(role))));
        return new Cookie("pulsepass_access_token", token);
    }

    @Test
    void listStates_organizer_forwardsGetWithJwtAndReturnsTargetResponse() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":[]}".getBytes()));

        mockMvc.perform(get("/states")
                        .param("page", "2")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"data\":[]}"));

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/states"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void listStates_noToken_returns401WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/states"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listStates_adminRole_returns403WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/states")
                        .cookie(this.accessCookie("admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listStates_targetError_returnsSameStatusAndBody() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(400)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"GEN00400\"}".getBytes()));

        mockMvc.perform(get("/states")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GEN00400"));
    }

    @Test
    void listStates_proxyFails_returns500Gen00500() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ServiceRequestException(new IllegalStateException("down")));

        mockMvc.perform(get("/states")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("GEN00500"));
    }

    @Test
    void listStateCities_organizer_forwardsGetWithJwtAndReturnsTargetResponse() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":[]}".getBytes()));

        mockMvc.perform(get("/states/k/cities")
                        .param("page", "2")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"data\":[]}"));

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/states/k/cities"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void listStateCities_keyWithEncodedHash_forwardsEncodedPath() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.ok().build());

        mockMvc.perform(get("/states/{key}/cities", "x#y")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk());

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/states/x%23y/cities"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void listStateCities_noToken_returns401WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/states/k/cities"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listStateCities_adminRole_returns403WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/states/k/cities")
                        .cookie(this.accessCookie("admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listStateCities_targetError_returnsSameStatusAndBody() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(400)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"GEN00400\"}".getBytes()));

        mockMvc.perform(get("/states/k/cities")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GEN00400"));
    }

    @Test
    void listStateCities_proxyFails_returns500Gen00500() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ServiceRequestException(new IllegalStateException("down")));

        mockMvc.perform(get("/states/k/cities")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("GEN00500"));
    }

    @Test
    void createEvent_organizer_forwardsPostWithJwtAndReturnsTargetResponse() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(201)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":[]}".getBytes()));

        mockMvc.perform(post("/organizations/k/events")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"data\":[]}"));

        verify(eventServiceProxy).forward(
                eq(HttpMethod.POST), eq("/event/organizations/k/events"),
                any(), eq(MediaType.APPLICATION_JSON), argThat(b -> Arrays.equals(b, requestBody)), any(Jwt.class));
    }

    @Test
    void createEvent_keyWithEncodedHash_forwardsEncodedPath() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.ok().build());

        mockMvc.perform(post("/organizations/{key}/events", "x#y")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        verify(eventServiceProxy).forward(
                eq(HttpMethod.POST), eq("/event/organizations/x%23y/events"),
                any(), eq(MediaType.APPLICATION_JSON), any(), any(Jwt.class));
    }

    @Test
    void createEvent_noToken_returns401WithoutCallingProxy() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        mockMvc.perform(post("/organizations/k/events")
                        .with(this.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void createEvent_adminRole_returns403WithoutCallingProxy() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        mockMvc.perform(post("/organizations/k/events")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void createEvent_withoutCsrf_returns403WithoutCallingProxy() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        mockMvc.perform(post("/organizations/k/events")
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void createEvent_targetError_returnsSameStatusAndBody() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(422)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"EVT00004\"}".getBytes()));

        mockMvc.perform(post("/organizations/k/events")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EVT00004"));
    }

    @Test
    void createEvent_proxyFails_returns500Gen00500() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ServiceRequestException(new IllegalStateException("down")));

        mockMvc.perform(post("/organizations/k/events")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("GEN00500"));
    }

    @Test
    void updateEvent_organizer_forwardsPutWithJwtAndReturnsTargetResponse() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":[]}".getBytes()));

        mockMvc.perform(put("/organizations/o1/events/k")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"data\":[]}"));

        verify(eventServiceProxy).forward(
                eq(HttpMethod.PUT), eq("/event/organizations/o1/events/k"),
                any(), eq(MediaType.APPLICATION_JSON), argThat(b -> Arrays.equals(b, requestBody)), any(Jwt.class));
    }

    @Test
    void updateEvent_keyWithEncodedHash_forwardsEncodedPath() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.ok().build());

        mockMvc.perform(put("/organizations/o1/events/{key}", "x#y")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        verify(eventServiceProxy).forward(
                eq(HttpMethod.PUT), eq("/event/organizations/o1/events/x%23y"),
                any(), eq(MediaType.APPLICATION_JSON), any(), any(Jwt.class));
    }

    @Test
    void updateEvent_noToken_returns401WithoutCallingProxy() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        mockMvc.perform(put("/organizations/o1/events/k")
                        .with(this.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateEvent_adminRole_returns403WithoutCallingProxy() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        mockMvc.perform(put("/organizations/o1/events/k")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateEvent_withoutCsrf_returns403WithoutCallingProxy() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        mockMvc.perform(put("/organizations/o1/events/k")
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateEvent_targetError_returnsSameStatusAndBody() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(404)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"EVT00003\"}".getBytes()));

        mockMvc.perform(put("/organizations/o1/events/k")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVT00003"));
    }

    @Test
    void updateEvent_proxyFails_returns500Gen00500() throws Exception {
        byte[] requestBody = "{\"name\":\"Festival\"}".getBytes();
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ServiceRequestException(new IllegalStateException("down")));

        mockMvc.perform(put("/organizations/o1/events/k")
                        .with(this.csrfToken())
                        .cookie(this.accessCookie("organizer"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("GEN00500"));
    }

    @Test
    void getEvent_organizer_forwardsGetWithJwtAndReturnsTargetResponse() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":[]}".getBytes()));

        mockMvc.perform(get("/organizations/o1/events/k")
                        .param("page", "2")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"data\":[]}"));

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/organizations/o1/events/k"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void getEvent_keyWithEncodedHash_forwardsEncodedPath() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.ok().build());

        mockMvc.perform(get("/organizations/o1/events/{key}", "x#y")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk());

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/organizations/o1/events/x%23y"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void getEvent_noToken_returns401WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/organizations/o1/events/k"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void getEvent_adminRole_returns403WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/organizations/o1/events/k")
                        .cookie(this.accessCookie("admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void getEvent_targetError_returnsSameStatusAndBody() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(404)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"EVT00003\"}".getBytes()));

        mockMvc.perform(get("/organizations/o1/events/k")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVT00003"));
    }

    @Test
    void getEvent_proxyFails_returns500Gen00500() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ServiceRequestException(new IllegalStateException("down")));

        mockMvc.perform(get("/organizations/o1/events/k")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("GEN00500"));
    }

    @Test
    void listEvents_organizer_forwardsGetWithJwtAndReturnsTargetResponse() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(200)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":[]}".getBytes()));

        mockMvc.perform(get("/organizations/k/events")
                        .param("page", "2")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"data\":[]}"));

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/organizations/k/events"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void listEvents_keyWithEncodedHash_forwardsEncodedPath() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.ok().build());

        mockMvc.perform(get("/organizations/{key}/events", "x#y")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isOk());

        verify(eventServiceProxy).forward(
                eq(HttpMethod.GET), eq("/event/organizations/x%23y/events"),
                any(), isNull(), isNull(), any(Jwt.class));
    }

    @Test
    void listEvents_noToken_returns401WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/organizations/k/events"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GEN00401"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listEvents_adminRole_returns403WithoutCallingProxy() throws Exception {
        mockMvc.perform(get("/organizations/k/events")
                        .cookie(this.accessCookie("admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GEN00403"));

        verify(eventServiceProxy, never()).forward(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listEvents_targetError_returnsSameStatusAndBody() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenReturn(ResponseEntity.status(400)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"GEN00400\"}".getBytes()));

        mockMvc.perform(get("/organizations/k/events")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GEN00400"));
    }

    @Test
    void listEvents_proxyFails_returns500Gen00500() throws Exception {
        when(eventServiceProxy.forward(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ServiceRequestException(new IllegalStateException("down")));

        mockMvc.perform(get("/organizations/k/events")
                        .cookie(this.accessCookie("organizer")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("GEN00500"));
    }
}
