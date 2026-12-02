package com.pulsepass.backofficegateway.unit.infrastructure.proxies.eventservice;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulsepass.backofficegateway.infrastructure.proxies.eventservice.EventServiceProxy;
import com.pulsepass.backofficegateway.unit.infrastructure.proxies.StubHttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.RestClient;

class EventServiceProxyTest {

    @Test
    void forward_configuredUrl_callsEventService() throws Exception {
        try (StubHttpServer stub = new StubHttpServer()) {
            stub.on("GET", "/event/states", StubHttpServer.Response.of(200, "{\"data\":[]}"));
            var proxy = new EventServiceProxy(stub.url(), RestClient.builder());

            var response = proxy.forward(
                    HttpMethod.GET,
                    "/event/states",
                    new MockHttpServletRequest("GET", "/states"),
                    null,
                    null,
                    null
            );

            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).isEqualTo("{\"data\":[]}".getBytes());
            assertThat(stub.received()).hasSize(1);
        }
    }
}
