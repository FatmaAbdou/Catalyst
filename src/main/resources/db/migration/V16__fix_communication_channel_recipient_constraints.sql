-- V15 adds the DEMO and SYSTEM channels. Reconcile the recipient constraint
-- so DEMO attempts can be saved per user and SYSTEM rows can represent either
-- a recipient-specific failure or a recipient-free system/publication record.
ALTER TABLE communications
    DROP CONSTRAINT IF EXISTS chk_communication_recipient_by_channel;

ALTER TABLE communications
    ADD CONSTRAINT chk_communication_recipient_by_channel
    CHECK (
        (
            channel IN ('EMAIL', 'SMS', 'DEMO')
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
        OR
        (
            channel = 'SYSTEM'
            AND num_nonnulls(
                recipient_user_id,
                recipient_donor_id,
                recipient_beneficiary_id
            ) <= 1
        )
    );
