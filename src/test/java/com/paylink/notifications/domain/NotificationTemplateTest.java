package com.paylink.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationTemplateTest {

    private final UUID paymentId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();

    @Test
    void amountsAreShownWithTwoDecimals() {
        NotificationTemplate template = new NotificationTemplate(
                "T", Channel.SMS, PaymentEventType.COMPLETED, "{amount} / {total}");
        PaymentEvent event = PaymentEvent.completed(
                paymentId, accountId, new BigDecimal("350"), new BigDecimal("352.5"));

        assertEquals("350.00 / 352.50", template.render(event));
    }

    @Test
    void aFailedEventWithoutAReasonIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PaymentEvent.failed(
                paymentId, accountId, BigDecimal.ONE, BigDecimal.ONE, " "));
    }

    @Test
    void defaultTemplatesExistForSmsPushAndEmailOnBothResults() {
        NotificationTemplates templates = NotificationTemplates.defaults();

        assertTrue(templates.find(Channel.SMS, PaymentEventType.COMPLETED).isPresent());
        assertTrue(templates.find(Channel.PUSH, PaymentEventType.COMPLETED).isPresent());
        assertTrue(templates.find(Channel.SMS, PaymentEventType.FAILED).isPresent());
        assertTrue(templates.find(Channel.PUSH, PaymentEventType.FAILED).isPresent());
        assertTrue(templates.find(Channel.EMAIL, PaymentEventType.COMPLETED).isPresent());
        assertTrue(templates.find(Channel.EMAIL, PaymentEventType.FAILED).isPresent());
    }
}
