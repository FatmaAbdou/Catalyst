-- Attribute each communication attempt to its sender and broadcast group.
-- Existing records are retained as legacy rows with a NULL sender/broadcast ID.
ALTER TABLE communications
    ADD COLUMN sender_user_id INTEGER REFERENCES users(user_id) ON DELETE SET NULL,
    ADD COLUMN broadcast_id UUID;

CREATE INDEX idx_communications_sender_user ON communications(sender_user_id);
CREATE INDEX idx_communications_broadcast_id ON communications(broadcast_id);
CREATE INDEX idx_communications_user_history
    ON communications(recipient_user_id, sender_user_id, sent_at DESC);

-- The demo and system channels are persisted through the same repository as real channels.
ALTER TABLE communications DROP CONSTRAINT communications_channel_check;
ALTER TABLE communications ADD CONSTRAINT communications_channel_check
    CHECK (channel IN ('EMAIL', 'SMS', 'FACEBOOK', 'INSTAGRAM', 'DEMO', 'SYSTEM'));
