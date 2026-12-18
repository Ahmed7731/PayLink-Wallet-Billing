-- Align the notification table with the Notification domain model:
-- UUID id and the rendered message, so JdbcNotificationRepository can persist notifications.

DROP TABLE IF EXISTS notification;

CREATE TABLE notification (
                              id UUID PRIMARY KEY,
                              payment_id UUID NOT NULL REFERENCES payment (id),
                              account_id UUID NOT NULL REFERENCES account (id),
                              channel VARCHAR(10) NOT NULL CHECK (channel IN ('SMS', 'EMAIL', 'PUSH')),
                              message VARCHAR(500) NOT NULL,
                              status VARCHAR(15) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'UNDELIVERED')),
                              attempts INTEGER NOT NULL DEFAULT 0,
                              last_attempt_at TIMESTAMPTZ,
                              created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_notification_status ON notification (status);