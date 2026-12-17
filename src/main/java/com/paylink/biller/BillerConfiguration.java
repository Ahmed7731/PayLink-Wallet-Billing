package com.paylink.biller;

import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.BillerSettings;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.common.config.ConfigProvider;
import com.paylink.payment.api.BillerGateway;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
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
            @Value("${paylink.biller.base-url:http://localhost:8080}") String baseUrl,
            @Value("${paylink.biller.electroco.signing-secret:electroco-v2-signing-secret}")
            String electrocoSigningSecret) {
        return new BillerAdapterFactory(Map.of(
                "ELECTROCO", new ElectroCoAdapter(baseUrl, electrocoSigningSecret, billerRestClient),
                "AQUACO", new AquaCoAdapter(baseUrl, billerRestClient),
                "TOPUPNET", topUpNetAdapter
        ));
    }

    @Bean
    public BillerSettings billerSettings(ConfigProvider configProvider) {
        return new BillerSettings(configProvider);
    }

    @Bean
    @Primary
    public BillerGateway realBillerGateway(
            BillerAdapterFactory billerAdapterFactory,
            @Value("${paylink.biller.base-url:http://localhost:8080}") String baseUrl) {
        return new RealBillerGateway(billerAdapterFactory, baseUrl + "/api/billers/topupnet/callback");
    }
}