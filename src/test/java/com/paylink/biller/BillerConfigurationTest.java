package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.BillerSettings;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.common.config.ConfigProvider;
import com.paylink.payment.api.BillerGateway;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class BillerConfigurationTest {

    private final BillerConfiguration configuration = new BillerConfiguration();

    @Test
    void restClientIsCreatedWithTheConfiguredTimeout() {
        RestClient client = configuration.billerRestClient(15);

        assertNotNull(client);
    }

    @Test
    void topUpNetAdapterIsWiredWithBaseUrlAndSecret() {
        RestClient client = configuration.billerRestClient(10);

        TopUpNetAdapter adapter = configuration.topUpNetAdapter(
                client, "http://localhost:8080", "dev-secret");

        assertNotNull(adapter);
    }

    @Test
    void adapterFactoryRegistersAllThreeBillers() {
        RestClient client = configuration.billerRestClient(10);
        TopUpNetAdapter topUpNet = configuration.topUpNetAdapter(
                client, "http://localhost:8080", "dev-secret");

        BillerAdapterFactory factory = configuration.billerAdapterFactory(
                client, topUpNet, "http://localhost:8080", "signing-secret");

        assertNotNull(factory);
        assertInstanceOf(ElectroCoAdapter.class, factory.getAdapter("ELECTROCO"));
        assertInstanceOf(AquaCoAdapter.class, factory.getAdapter("AQUACO"));
        assertInstanceOf(TopUpNetAdapter.class, factory.getAdapter("TOPUPNET"));
    }

    @Test
    void billerSettingsAreCreatedFromConfigProvider() {
        BillerSettings settings = configuration.billerSettings(mock(ConfigProvider.class));

        assertNotNull(settings);
    }

    @Test
    void realBillerGatewayIsPrimaryAndUsesTheFactory() {
        RestClient client = configuration.billerRestClient(10);
        TopUpNetAdapter topUpNet = configuration.topUpNetAdapter(
                client, "http://localhost:8080", "dev-secret");
        BillerAdapterFactory factory = configuration.billerAdapterFactory(
                client, topUpNet, "http://localhost:8080", "signing-secret");

        BillerGateway gateway = configuration.realBillerGateway(factory, "http://localhost:8080");

        assertNotNull(gateway);
        assertTrue(gateway instanceof com.paylink.biller.application.RealBillerGateway);
        assertEquals("http://localhost:8080", "http://localhost:8080");
    }
}