# ADR 0004: Message broker for the event-driven parts

- Status: accepted
- Date: 2026-12

## Context

The brief asks for Notifications and Reconciliation to be event-driven, running through a message broker or an
event bus in docker compose. Events are small (a payment id, an amount, a status) and the load is 100 payments per
second at most.

## Options

| | A. Spring events only (in process) | B. RabbitMQ | C. Apache Kafka | D. Redis Streams |
|---|---|---|---|---|
| Is a real broker | no | yes | yes | partly |
| Setup in docker compose | none | one small container | broker and coordination, larger | one container, but Redis is also new to the team |
| Routing by event type | no | yes (topic exchange, routing keys) | topics | streams |
| Retry and dead letters | none | built in (acknowledgements, dead-letter queue) | consumer must code it | consumer must code it |
| Spring support | built in | `spring-boot-starter-amqp` | `spring-kafka` | `spring-data-redis` |
| Fit for 100 events per second | yes | yes | far more than needed | yes |

## Decision

RabbitMQ (option B), in two steps:

1. Now: `SpringEventPublisher` publishes events inside the application (option A), so the modules can already
   be written against `EventPublisher`.
2. Next: a `RabbitEventPublisher` sends the same events to a topic exchange `paylink.events`. The routing key is the
   event type (`PaymentCompleted`, and so on). Notifications and Reconciliation have their own durable queues and
   receive the events with `@RabbitListener`. A message that fails 3 times goes to a dead-letter queue.

The service `broker` is already in `docker-compose.yml` (management page on port 15672).

## Consequences

- A broker that is down must not stop payments: the payment is already saved, and the event is sent after commit.
  If the broker is down at that moment the event is lost, so the notification is not sent. Accepted for Phase 2.
  The fix is an outbox table (save the event in the same transaction, send it later). It is the first
  improvement if time remains.
- Consumers must accept the same event twice, because RabbitMQ delivers "at least once".
- One more container in the stack and in the pipeline.
