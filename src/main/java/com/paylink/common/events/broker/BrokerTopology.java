package com.paylink.common.events.broker;

import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.common.events.SettlementFileReceived;
import java.util.List;

/**
 * Names of the exchange and the queues of the message broker (ADR 0004).
 * Listeners use the queue names, for example @RabbitListener(queues = BrokerTopology.NOTIFICATIONS_QUEUE).
 * The routing key of a message is the event type, which is the simple name of the event class.
 */
public final class BrokerTopology {

    /** The topic exchange that receives every event. */
    public static final String EXCHANGE = "paylink.events";

    /** Messages that a listener could not process after 3 tries end here. */
    public static final String DEAD_LETTER_EXCHANGE = "paylink.events.dlx";
    public static final String DEAD_LETTER_QUEUE = "paylink.dead-letters";

    /** Queue of the Notifications module. */
    public static final String NOTIFICATIONS_QUEUE = "paylink.notifications";

    /** Queue of the Reconciliation module. */
    public static final String RECONCILIATION_QUEUE = "paylink.reconciliation";

    public static final List<String> NOTIFICATION_EVENTS = List.of(
            PaymentCompleted.class.getSimpleName(),
            PaymentFailed.class.getSimpleName(),
            PaymentUnknown.class.getSimpleName(),
            PaymentRefunded.class.getSimpleName());

    public static final List<String> RECONCILIATION_EVENTS = List.of(
            SettlementFileReceived.class.getSimpleName());

    private BrokerTopology() {
    }
}
