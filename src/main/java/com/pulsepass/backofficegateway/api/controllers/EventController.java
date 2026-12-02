package com.pulsepass.backofficegateway.api.controllers;

import com.pulsepass.backofficegateway.infrastructure.proxies.eventservice.EventServiceProxy;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

@RestController
public class EventController {

    private final EventServiceProxy eventServiceProxy;

    public EventController(EventServiceProxy eventServiceProxy) {
        this.eventServiceProxy = eventServiceProxy;
    }

    @GetMapping("/states")
    public ResponseEntity<byte[]> listStates(HttpServletRequest request, @AuthenticationPrincipal Jwt jwt) {
        return this.eventServiceProxy.forward(HttpMethod.GET, "/event/states", request, null, null, jwt);
    }

    @GetMapping("/states/{stateKey}/cities")
    public ResponseEntity<byte[]> listStateCities(
            HttpServletRequest request,
            @PathVariable String stateKey,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return this.eventServiceProxy.forward(
                HttpMethod.GET,
                "/event/states/" + UriUtils.encodePathSegment(stateKey, StandardCharsets.UTF_8) + "/cities",
                request, null, null, jwt);
    }

    @PostMapping("/organizations/{organizationKey}/events")
    public ResponseEntity<byte[]> createEvent(
            HttpServletRequest request,
            @PathVariable String organizationKey,
            @RequestBody(required = false) byte[] body,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return this.eventServiceProxy.forward(
                HttpMethod.POST,
                "/event/organizations/" + UriUtils.encodePathSegment(organizationKey, StandardCharsets.UTF_8)
                        + "/events",
                request, MediaType.APPLICATION_JSON, body, jwt);
    }

    @PutMapping("/organizations/{organizationKey}/events/{eventKey}")
    public ResponseEntity<byte[]> updateEvent(
            HttpServletRequest request,
            @PathVariable String organizationKey,
            @PathVariable String eventKey,
            @RequestBody(required = false) byte[] body,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return this.eventServiceProxy.forward(
                HttpMethod.PUT,
                "/event/organizations/" + UriUtils.encodePathSegment(organizationKey, StandardCharsets.UTF_8)
                        + "/events/" + UriUtils.encodePathSegment(eventKey, StandardCharsets.UTF_8),
                request, MediaType.APPLICATION_JSON, body, jwt);
    }

    @GetMapping("/organizations/{organizationKey}/events/{eventKey}")
    public ResponseEntity<byte[]> getEvent(
            HttpServletRequest request,
            @PathVariable String organizationKey,
            @PathVariable String eventKey,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return this.eventServiceProxy.forward(
                HttpMethod.GET,
                "/event/organizations/" + UriUtils.encodePathSegment(organizationKey, StandardCharsets.UTF_8)
                        + "/events/" + UriUtils.encodePathSegment(eventKey, StandardCharsets.UTF_8),
                request, null, null, jwt);
    }

    @GetMapping("/organizations/{organizationKey}/events")
    public ResponseEntity<byte[]> listEvents(
            HttpServletRequest request,
            @PathVariable String organizationKey,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return this.eventServiceProxy.forward(
                HttpMethod.GET,
                "/event/organizations/" + UriUtils.encodePathSegment(organizationKey, StandardCharsets.UTF_8)
                        + "/events",
                request, null, null, jwt);
    }
}
