package com.pulsepass.backofficegateway.integration;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import com.pulsepass.backofficegateway.common.MockTools;
import com.pulsepass.backofficegateway.common.TokenTools;
import io.restassured.response.Response;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TestGetEvent extends BaseIntegrationTest {

    private static final String GET_EVENT = "/organizations/{organization_key}/events/{event_key}";

    @Test
    @SuppressWarnings("unchecked")
    void getEvent_organizerCookie_forwardsAgentKeyAndReturnsTargetBody() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        String eventKey = UUID.randomUUID().toString();
        String legalPersonKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_event_key",
                Map.of("organization_key", organizationKey, "event_key", eventKey),
                Map.of("payload", Map.of("organization_key", organizationKey, "event_key", eventKey)));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", legalPersonKey,
                        "realm_access", Map.of("roles", List.of("organizer"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                    .header("selected-agent-key", "forged-agent")
                    .header("selected-user-key", "forged-user")
                    .header("selected-user-roles", "forged-role")
                    .header("internal-token", "forged-token")
                .when()
                    .get(GET_EVENT, organizationKey, eventKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.contentType()).isEqualTo("application/json");
        assertThat(response.jsonPath().getMap("$")).isEqualTo(Map.ofEntries(
                Map.entry("event_key", eventKey),
                Map.entry("organization_key", organizationKey),
                Map.entry("name", "Festival Pulse"),
                Map.entry("description", "Noite de música ao vivo."),
                Map.entry("venue_name", "Arena Pulse"),
                Map.entry("address", "Rua das Flores, 100"),
                Map.entry("cover_image_url", "https://example.com/cover.jpg"),
                Map.entry("starts_at", "2026-12-20T22:00:00Z"),
                Map.entry("gates_open_at", "2026-12-20T20:00:00Z"),
                Map.entry("sales_open_at", "2026-12-10T12:00:00Z"),
                Map.entry("event_status", "DRAFT"),
                Map.entry("city", Map.of(
                        "city_key", "city-from-target",
                        "name", "São Paulo",
                        "state", Map.of(
                                "state_key", "state-from-target",
                                "acronym", "SP",
                                "name", "São Paulo"))),
                Map.entry("created_at", "2026-12-01T10:00:00Z"),
                Map.entry("updated_at", "2026-12-01T10:00:00Z")));

        List<Map<String, Object>> requests = MockTools.retrieveRequests(
                "GET", "/event/organizations/" + organizationKey + "/events/" + eventKey);
        assertThat(requests).hasSize(1);
        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.putAll((Map<String, List<String>>) requests.get(0).get("headers"));
        assertThat(headers.get("selected-agent-key")).containsExactly(legalPersonKey);
        assertThat(headers.get("selected-user-roles")).containsExactly("organizer");
        assertThat(headers).doesNotContainKey("internal-token");
        assertThat(headers).doesNotContainKey("Authorization");
        assertThat(headers).doesNotContainKey("Cookie");
    }

    @Test
    void getEvent_noCookie_returns401Gen00401WithoutCallingTarget() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        String eventKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_event_key",
                Map.of("organization_key", organizationKey, "event_key", eventKey));

        Response response = given()
                    .header("Accept-Language", "en")
                .when()
                    .get(GET_EVENT, organizationKey, eventKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.jsonPath().getString("code")).isEqualTo("GEN00401");
        assertThat(MockTools.retrieveRequests(
                "GET", "/event/organizations/" + organizationKey + "/events/" + eventKey)).isEmpty();
    }

    @Test
    void getEvent_adminCookie_returns403Gen00403WithoutCallingTarget() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        String eventKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_event_key",
                Map.of("organization_key", organizationKey, "event_key", eventKey));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", UUID.randomUUID().toString(),
                        "realm_access", Map.of("roles", List.of("admin"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                    .header("Accept-Language", "en")
                .when()
                    .get(GET_EVENT, organizationKey, eventKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.jsonPath().getString("code")).isEqualTo("GEN00403");
        assertThat(MockTools.retrieveRequests(
                "GET", "/event/organizations/" + organizationKey + "/events/" + eventKey)).isEmpty();
    }

    @Test
    void getEvent_targetNotFound_returnsTargetStatusAndBody() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        String eventKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_event_key_not_found",
                Map.of("organization_key", organizationKey, "event_key", eventKey));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", UUID.randomUUID().toString(),
                        "realm_access", Map.of("roles", List.of("organizer"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                .when()
                    .get(GET_EVENT, organizationKey, eventKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.contentType()).isEqualTo("application/json");
        assertThat(response.jsonPath().getString("code")).isEqualTo("EVT00003");
        assertThat(response.jsonPath().getString("title")).isNotBlank();
        assertThat(response.jsonPath().getString("message")).isNotBlank();
        assertThat(response.jsonPath().getList("extra_fields")).isEmpty();
    }

    @Test
    void getEvent_targetDropsConnection_returns500Gen00500WithoutDetails() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        String eventKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_event_key_dropped_connection",
                Map.of("organization_key", organizationKey, "event_key", eventKey));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", UUID.randomUUID().toString(),
                        "realm_access", Map.of("roles", List.of("organizer"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                    .header("Accept-Language", "en")
                .when()
                    .get(GET_EVENT, organizationKey, eventKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.jsonPath().getMap("$")).isEqualTo(Map.of(
                "title", "Internal Server Error",
                "message", "An unexpected error occurred. Please try again later.",
                "code", "GEN00500",
                "extra_fields", List.of()));
    }

    @Test
    void preflight_get_returnsAllowedOriginCredentialsAndHeaders() {
        MockTools.clearMocker();

        Response response = given()
                    .header("Origin", "http://localhost:3000")
                    .header("Access-Control-Request-Method", "GET")
                    .header("Access-Control-Request-Headers", "content-type, x-xsrf-token")
                .when()
                    .options("/organizations/any-key/events/any-event")
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.header("Access-Control-Allow-Origin")).isEqualTo("http://localhost:3000");
        assertThat(response.header("Access-Control-Allow-Credentials")).isEqualTo("true");
        assertThat(response.header("Access-Control-Allow-Headers")).isEqualTo("content-type, x-xsrf-token");
    }
}
