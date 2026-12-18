-- Keep the original identity key and any historical notification rows.
ALTER TABLE notification ADD COLUMN delivery_id UUID UNIQUE;
ALTER TABLE notification ADD COLUMN rendered_message TEXT;

INSERT INTO notification_template (code, channel, event_type, body) VALUES
    ('SMS_COMPLETED', 'SMS', 'COMPLETED', 'PayLink: your payment of {amount} EGP is complete. Total charged: {total} EGP.'),
    ('PUSH_COMPLETED', 'PUSH', 'COMPLETED', 'Payment completed: {amount} EGP (total {total} EGP).'),
    ('SMS_FAILED', 'SMS', 'FAILED', 'PayLink: your payment of {amount} EGP failed. Reason: {reason}'),
    ('PUSH_FAILED', 'PUSH', 'FAILED', 'Payment failed: {amount} EGP. Reason: {reason}')
ON CONFLICT (code) DO NOTHING;
