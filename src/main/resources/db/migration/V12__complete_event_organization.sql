-- Older rows have no saved subtype. Preserve them explicitly as GENERAL.
ALTER TABLE events
    ADD COLUMN event_type VARCHAR(20) NOT NULL DEFAULT 'GENERAL'
        CHECK (event_type IN ('GENERAL', 'WORKSHOP', 'FUNDRAISER')),
    ADD COLUMN instructor VARCHAR(200),
    ADD COLUMN topic VARCHAR(200),
    ADD COLUMN prerequisite_skills TEXT,
    ADD COLUMN fundraising_goal NUMERIC(12, 2)
        CHECK (fundraising_goal IS NULL OR fundraising_goal >= 0);

ALTER TABLE event_registrations
    ADD COLUMN cancelled_by_event BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE communications
    ADD COLUMN event_id INTEGER REFERENCES events(event_id) ON DELETE SET NULL,
    ADD COLUMN subject VARCHAR(200),
    ADD COLUMN error_message TEXT;

-- Preserve the existing outcomes and distinguish simulated delivery from real delivery.
ALTER TABLE communications DROP CONSTRAINT communications_sending_status_check;
ALTER TABLE communications ADD CONSTRAINT communications_sending_status_check
    CHECK (sending_status IN ('PENDING', 'SENT', 'FAILED', 'SIMULATED'));
CREATE INDEX idx_communications_event ON communications(event_id);
