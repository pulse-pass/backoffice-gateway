package com.pulsepass.backofficegateway.infrastructure.proxies.eventservice;

import com.pulsepass.backofficegateway.infrastructure.proxies.ServiceProxy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class EventServiceProxy extends ServiceProxy {

    public EventServiceProxy(
            @Value("${app.event-service.url}") String url,
            RestClient.Builder restClientBuilder
    ) {
        super("event-service", url, restClientBuilder);
    }
}
