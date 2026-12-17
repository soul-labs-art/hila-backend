CREATE TABLE opportunity_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    need_id UUID NOT NULL REFERENCES needs(id),
    reporter_id UUID NOT NULL REFERENCES users(id),
    reason VARCHAR(1000) NOT NULL CHECK (btrim(reason) <> ''),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ,
    resolved_by UUID REFERENCES users(id),
    resolution VARCHAR(1000),
    UNIQUE (need_id, reporter_id),
    CHECK ((resolved_at IS NULL AND resolved_by IS NULL AND resolution IS NULL)
        OR (resolved_at IS NOT NULL AND resolved_by IS NOT NULL AND resolution IS NOT NULL AND btrim(resolution) <> ''))
);
CREATE INDEX ix_opportunity_reports_queue
    ON opportunity_reports (created_at DESC, id DESC) WHERE resolved_at IS NULL;

ALTER TABLE applications ADD COLUMN reminder_queued_at TIMESTAMPTZ;
CREATE INDEX ix_commitment_reminder_queue ON applications (need_id, id)
    WHERE commitment_status = 'CONFIRMED' AND reminder_queued_at IS NULL;
