-- Retain foreign keys for attendance, hours and audit history without enabling sign-in.
ALTER TABLE users ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_closed_account CHECK (deleted_at IS NULL OR
        (status='SUSPENDED' AND email_verified_at IS NULL AND password_hash='!' AND display_name='Cuenta eliminada'));

CREATE TABLE support_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_key UUID UNIQUE NOT NULL,
    kind VARCHAR(24) NOT NULL CHECK(kind IN ('PETITION','COMPLAINT','CLAIM','DATA_QUERY','DATA_CLAIM')),
    contact_email VARCHAR(320) NOT NULL,
    description TEXT NOT NULL CHECK (length(btrim(description)) BETWEEN 1 AND 4000),
    policy_version VARCHAR(40) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    token_expires_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','IN_PROGRESS','CLOSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revision INTEGER NOT NULL DEFAULT 0,
    handled_by UUID REFERENCES users(id),
    due_on DATE,
    extension_reason VARCHAR(500),
    answer TEXT CHECK (length(btrim(answer)) BETWEEN 1 AND 4000),
    CHECK ((status='CLOSED') = (answer IS NOT NULL))
);
CREATE INDEX ix_support_queue ON support_requests(status, created_at, id);

CREATE TABLE policy_publications (
    version VARCHAR(40) PRIMARY KEY,
    content TEXT NOT NULL,
    alerts_content TEXT NOT NULL,
    published_at TIMESTAMPTZ NOT NULL
);
