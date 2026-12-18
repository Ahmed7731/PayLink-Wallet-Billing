package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.web.BillerCallbackController;
import com.paylink.common.Money;
import com.paylink.common.audit.InMemoryAuditRecorder;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class BillerCallbackDuplicateTest {

    private static final class FakeJdbc extends JdbcTemplate {
        private int countCalls;
        private final List<String> insertedStatuses = new ArrayList<>();

        @Override
        @SuppressWarnings("unchecked")
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            if (sql.contains("COUNT(*)")) {
                countCalls++;
                return (T) Integer.valueOf(countCalls == 1 ? 0 : 1);
            }
            throw new UnsupportedOperationException(sql);
        }

        @Override
        public <T> List<T> queryForList(String sql, Class<T> elementType, Object... args) {
            if (sql.contains("SELECT status FROM payment")) {
                return List.of(elementType.cast("SENT_TO_BILLER"));
            }
            return List.of();
        }

        @Override
        public int update(String sql, Object... args) {
            if (args != null && args.length >= 5) {
                insertedStatuses.add(String.valueOf(args[4]));
            }
            return 1;
        }
    }

    @Test
    void duplicateCallbackIsIgnoredAndLogged() {
        UUID paymentId = UUID.randomUUID();
        PaymentView completed = new PaymentView(
                paymentId, "PL-TEST-1", UUID.randomUUID(), null, 3L, null,
                "TU-1", Money.of("100.00"), Money.of("1.50"), Money.of("101.50"),
                PaymentStatus.COMPLETED, null, Instant.now(), Instant.now());

        PaymentService payments = mock(PaymentService.class);
        when(payments.applyCallback(any())).thenReturn(completed);

        InMemoryAuditRecorder audit = new InMemoryAuditRecorder();
        FakeJdbc jdbc = new FakeJdbc();

        // null RestClient is fine: handleCallback only verifies the secret and normalizes outcome
        TopUpNetAdapter adapter = new TopUpNetAdapter("http://localhost:8080", "dev-secret", null);
        BillerCallbackController controller = new BillerCallbackController(adapter, payments, jdbc, audit);

        Map<String, Object> body = Map.of(
                "eventId", "EVT-DUP-1",
                "topupReference", "TU-1",
                "paymentReference", "PL-TEST-1",
                "status", "success");

        Map<String, Object> first = controller.callback("dev-secret", body);
        assertEquals("APPLIED", first.get("status"));

        Map<String, Object> second = controller.callback("dev-secret", body);
        assertEquals("IGNORED_DUPLICATE", second.get("status"));

        assertTrue(jdbc.insertedStatuses.contains("APPLIED"));
        assertEquals(1, jdbc.insertedStatuses.size(), "a duplicate must not insert a second event row");

        boolean logged = audit.entries().stream().anyMatch(e ->
                "CALLBACK_IGNORED_DUPLICATE".equals(e.action())
                        && "EVT-DUP-1".equals(e.entityId()));
        assertTrue(logged, "duplicate callback must be logged in audit_log");
    }
}