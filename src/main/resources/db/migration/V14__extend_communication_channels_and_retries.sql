
-- Extend communication history to support public social-media posts
-- and traceable delivery retries.

-- 1. Allow the additional communication channels.
ALTER TABLE communications
    DROP CONSTRAINT communications_channel_check;

ALTER TABLE communications
    ADD CONSTRAINT communications_channel_check
    CHECK (channel IN ('EMAIL', 'SMS', 'FACEBOOK', 'INSTAGRAM'));

-- 2. Personal notifications must have exactly one recipient.
--    Public social-media posts must not have personal recipients.
ALTER TABLE communications
    DROP CONSTRAINT chk_communication_exactly_one_recipient;

ALTER TABLE communications
    ADD CONSTRAINT chk_communication_recipient_by_channel
    CHECK (
        (
            channel IN ('EMAIL', 'SMS')
            AND num_nonnulls(
                recipient_user_id,
                recipient_donor_id,
                recipient_beneficiary_id
            ) = 1
        )
        OR
        (
            channel IN ('FACEBOOK', 'INSTAGRAM')
            AND num_nonnulls(
                recipient_user_id,
                recipient_donor_id,
                recipient_beneficiary_id
            ) = 0
        )
    );

-- 3. Link a retry to the communication attempt it retries.
ALTER TABLE communications
    ADD COLUMN retry_of_communication_id INTEGER
        REFERENCES communications(communication_id) ON DELETE SET NULL;

-- 4. Index retry lookups.
CREATE INDEX idx_communications_retry_of
    ON communications(retry_of_communication_id);

