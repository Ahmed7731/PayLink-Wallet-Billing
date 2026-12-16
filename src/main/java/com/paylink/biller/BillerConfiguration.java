package com.paylink.biller;

import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class BillerConfiguration {

    @Bean
    public RestClient billerRestClient(@Value("${paylink.biller.timeout-seconds:10}") int timeoutSeconds) {
        return HttpClients.create(timeoutSeconds);
    }

    @Bean
    public TopUpNetAdapter topUpNetAdapter(
            RestClient billerRestClient,
            @Value("${paylink.biller.base-url:http://localhost:8080}") String baseUrl,
            @Value("${paylink.biller.callback-secret:dev-secret}") String callbackSecret) {
        return new TopUpNetAdapter(baseUrl, callbackSecret, billerRestClient);
    }

    @Bean
    public BillerAdapterFactory billerAdapterFactory(
            RestClient billerRestClient,
            TopUpNetAdapter topUpNetAdapter,
            @Value("${paylink.biller.base-url:http://localhost:8080}") String baseUrl) {
        return new BillerAdapterFactory(Map.of(
                "ELECTROCO", new ElectroCoAdapter(baseUrl, billerRestClient),
                "AQUACO", new AquaCoAdapter(baseUrl, billerRestClient),
                "TOPUPNET", topUpNetAdapter
        ));
    }
}