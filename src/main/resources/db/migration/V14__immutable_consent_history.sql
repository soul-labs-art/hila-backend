CREATE TABLE consent_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    consent_type VARCHAR(40) NOT NULL,
    previous_enabled BOOLEAN NOT NULL,
    enabled BOOLEAN NOT NULL,
    previous_document_version VARCHAR(40),
    document_version VARCHAR(40),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_consent_history_user_occurred
    ON consent_history(user_id, occurred_at DESC, id DESC);

INSERT INTO consent_history(
    user_id, actor_id, consent_type, previous_enabled, enabled,
    previous_document_version, document_version, occurred_at)
SELECT user_id, user_id, consent_type, false, true, NULL, document_version, accepted_at
FROM consents
WHERE consent_type = 'OPPORTUNITY_ALERTS'
UNION ALL
SELECT user_id, user_id, consent_type, true, false, document_version, document_version, revoked_at
FROM consents
WHERE consent_type = 'OPPORTUNITY_ALERTS' AND revoked_at IS NOT NULL;

CREATE FUNCTION reject_consent_history_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'consent history is append-only';
END;
$$;

CREATE TRIGGER tr_consent_history_immutable
    BEFORE UPDATE OR DELETE ON consent_history
    FOR EACH ROW EXECUTE FUNCTION reject_consent_history_mutation();
