-- Historical ticket timestamps are not proof of individual message reads.
ALTER TABLE support_messages ADD COLUMN read_at TIMESTAMPTZ;
ALTER TABLE support_messages ADD COLUMN notification_id BIGINT;
CREATE UNIQUE INDEX ux_support_message_notification ON support_messages(notification_id)
    WHERE notification_id IS NOT NULL;
