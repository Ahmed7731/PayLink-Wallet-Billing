package com.paylink.biller;

import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.BillerSettings;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.PaymentTimeoutService;
import com.paylink.biller.application.RetryScheduler;
import com.paylink.biller.application.StatusQueryRetryRecorder;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.payments.api.PaymentStateService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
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

    @Bean
    public BillerSettings billerSettings(JdbcTemplate jdbc) {
        return new BillerSettings(jdbc);
    }

    @Bean
    public PaymentTimeoutService paymentTimeoutService(
            PaymentStateService paymentStateService,
            BillerSettings billerSettings,
            RetryScheduler retryScheduler,
            StatusQueryRetryRecorder recorder) {
        return new PaymentTimeoutService(
                paymentStateService, billerSettings, retryScheduler, recorder);
    }
}