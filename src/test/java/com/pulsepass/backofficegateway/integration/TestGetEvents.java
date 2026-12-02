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

class TestGetEvents extends BaseIntegrationTest {

    private static final String GET_EVENTS = "/organizations/{organization_key}/events";

    @Test
    @SuppressWarnings("unchecked")
    void listEvents_organizerCookie_forwardsAgentKeyAndReturnsTargetBody() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        String legalPersonKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events",
                Map.of("organization_key", organizationKey));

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
                    .queryParam("event_status", "DRAFT")
                    .queryParam("name", "Festival")
                    .queryParam("page", "2")
                    .queryParam("page_size", "10")
                .when()
                    .get(GET_EVENTS, organizationKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.contentType()).isEqualTo("application/json");
        assertThat(response.jsonPath().getMap("$")).isEqualTo(Map.of(
                "data", List.of(Map.of(
                        "event_key", "event-from-target",
                        "name", "Festival Pulse",
                        "venue_name", "Arena Pulse",
                        "cover_image_url", "https://example.com/cover.jpg",
                        "starts_at", "2026-12-20T22:00:00Z",
                        "sales_open_at", "2026-12-10T12:00:00Z",
                        "event_status", "DRAFT",
                        "city", Map.of(
                        "city_key", "city-from-target",
                        "name", "São Paulo",
                        "state", Map.of(
                                "state_key", "state-from-target",
                                "acronym", "SP",
                                "name", "São Paulo")),
                        "created_at", "2026-12-01T10:00:00Z",
                        "updated_at", "2026-12-01T10:00:00Z")),
                "pagination", Map.of("page", 1, "page_size", 30)));

        List<Map<String, Object>> requests = MockTools.retrieveRequests(
                "GET", "/event/organizations/" + organizationKey + "/events");
        assertThat(requests).hasSize(1);
        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.putAll((Map<String, List<String>>) requests.get(0).get("headers"));
        assertThat(headers.get("selected-agent-key")).containsExactly(legalPersonKey);
        assertThat(headers.get("selected-user-roles")).containsExactly("organizer");
        assertThat(headers).doesNotContainKey("internal-token");
        assertThat(headers).doesNotContainKey("Authorization");
        assertThat(headers).doesNotContainKey("Cookie");
        Map<String, List<String>> query = (Map<String, List<String>>) requests.get(0).get("queryStringParameters");
        assertThat(query.get("event_status")).containsExactly("DRAFT");
        assertThat(query.get("name")).containsExactly("Festival");
        assertThat(query.get("page")).containsExactly("2");
        assertThat(query.get("page_size")).containsExactly("10");
    }

    @Test
    void listEvents_noCookie_returns401Gen00401WithoutCallingTarget() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events",
                Map.of("organization_key", organizationKey));

        Response response = given()
                    .header("Accept-Language", "en")
                .when()
                    .get(GET_EVENTS, organizationKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.jsonPath().getString("code")).isEqualTo("GEN00401");
        assertThat(MockTools.retrieveRequests(
                "GET", "/event/organizations/" + organizationKey + "/events")).isEmpty();
    }

    @Test
    void listEvents_adminCookie_returns403Gen00403WithoutCallingTarget() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events",
                Map.of("organization_key", organizationKey));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", UUID.randomUUID().toString(),
                        "realm_access", Map.of("roles", List.of("admin"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                    .header("Accept-Language", "en")
                .when()
                    .get(GET_EVENTS, organizationKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.jsonPath().getString("code")).isEqualTo("GEN00403");
        assertThat(MockTools.retrieveRequests(
                "GET", "/event/organizations/" + organizationKey + "/events")).isEmpty();
    }

    @Test
    void listEvents_targetBadRequest_returnsTargetStatusAndBody() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_bad_request",
                Map.of("organization_key", organizationKey));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", UUID.randomUUID().toString(),
                        "realm_access", Map.of("roles", List.of("organizer"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                .when()
                    .get(GET_EVENTS, organizationKey)
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.contentType()).isEqualTo("application/json");
        assertThat(response.jsonPath().getString("code")).isEqualTo("GEN00400");
        assertThat(response.jsonPath().getString("title")).isNotBlank();
        assertThat(response.jsonPath().getString("message")).isNotBlank();
        assertThat(response.jsonPath().getList("extra_fields")).isEmpty();
    }

    @Test
    void listEvents_targetDropsConnection_returns500Gen00500WithoutDetails() {
        MockTools.clearMocker();
        String organizationKey = UUID.randomUUID().toString();
        MockTools.addExpectation(
                "event-service/get-event_organizations_organization_key_events_dropped_connection",
                Map.of("organization_key", organizationKey));

        String token = TokenTools.sign("http://pulse-pass-keycloak:8080/realms/pulse-pass",
                Instant.now().minusSeconds(60), Instant.now().plusSeconds(300),
                Map.of("person_key", UUID.randomUUID().toString(), "legal_person_key", UUID.randomUUID().toString(),
                        "realm_access", Map.of("roles", List.of("organizer"))));

        Response response = given()
                    .cookie("pulsepass_access_token", token)
                    .header("Accept-Language", "en")
                .when()
                    .get(GET_EVENTS, organizationKey)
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
                    .options("/organizations/any-key/events")
                .then()
                    .extract().response();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.header("Access-Control-Allow-Origin")).isEqualTo("http://localhost:3000");
        assertThat(response.header("Access-Control-Allow-Credentials")).isEqualTo("true");
        assertThat(response.header("Access-Control-Allow-Headers")).isEqualTo("content-type, x-xsrf-token");
    }
}
