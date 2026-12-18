package com.paylink.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * End-to-end API and PostgreSQL integration tests, plus OpenAPI endpoint check.
 */
class ApiAndDatabaseIntegrationTest extends AbstractIntegrationTest {

    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete");

    @Test
    void fullPaymentFlowPersistsToDatabaseAndUpdatesWalletLedger() {
        AccountView sara = createCustomerWithBalance("1000.00");
        BillerServiceView electricity = createElectricityService();

        InquiryView inquiry = inquireElectricity(sara.id(), electricity.id(), "12345671");
        assertEquals(Money.of("352.50"), inquiry.totalAmount());

        ResponseEntity<PaymentView> payResponse = pay(
                sara.id(), inquiry.inquiryReference(), "it-pay-" + UUID.randomUUID());
        assertEquals(HttpStatus.CREATED, payResponse.getStatusCode());
        PaymentView paid = payResponse.getBody();
        assertNotNull(paid);
        assertEquals(PaymentStatus.COMPLETED, paid.status());

        ResponseEntity<PaymentView> loaded = rest.getForEntity(
                "/api/payments/" + paid.id(), PaymentView.class);
        assertEquals(HttpStatus.OK, loaded.getStatusCode());
        assertNotNull(loaded.getBody());
        assertEquals(paid.id(), loaded.getBody().id());
        assertEquals(PaymentStatus.COMPLETED, loaded.getBody().status());

        ResponseEntity<JsonNode> transitions = rest.getForEntity(
                "/api/payments/" + paid.id() + "/transitions", JsonNode.class);
        assertEquals(HttpStatus.OK, transitions.getStatusCode());
        assertNotNull(transitions.getBody());
        assertTrue(transitions.getBody().size() >= 4);

        WalletBalance balance = getBalance(sara.walletId());
        assertEquals(Money.of("647.50"), balance.available());
        assertEquals(Money.ZERO, balance.held());

        ResponseEntity<JsonNode> transactions = rest.getForEntity(
                "/api/wallets/" + sara.walletId() + "/transactions", JsonNode.class);
        assertEquals(HttpStatus.OK, transactions.getStatusCode());
        assertNotNull(transactions.getBody());
        assertTrue(transactions.getBody().size() >= 2);
    }

    @Test
    void openApiExposesAtLeastTwentyDocumentedEndpoints() {
        ResponseEntity<JsonNode> response = rest.getForEntity("/v3/api-docs", JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode root = response.getBody();
        assertNotNull(root);
        JsonNode paths = root.get("paths");
        assertNotNull(paths);

        int operationCount = 0;
        Iterator<JsonNode> pathNodes = paths.elements();
        while (pathNodes.hasNext()) {
            JsonNode pathItem = pathNodes.next();
            Iterator<String> fieldNames = pathItem.fieldNames();
            while (fieldNames.hasNext()) {
                if (HTTP_METHODS.contains(fieldNames.next().toLowerCase())) {
                    operationCount++;
                }
            }
        }
        assertTrue(operationCount >= 20, "Expected at least 20 OpenAPI endpoints, found " + operationCount);
    }
}
