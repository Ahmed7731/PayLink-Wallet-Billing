package com.paylink.biller.infrastructure.http;

import java.time.Duration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Creates a RestClient with the configured live biller timeout (10 seconds by default).
 * A timeout or network error raises RestClientException, which adapters catch and turn into UNKNOWN (FR-13).
 */
public final class HttpClients {

    private HttpClients() {
    }

    public static RestClient create(int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}