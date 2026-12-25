ALTER TABLE organizations ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_closed_organization CHECK (deleted_at IS NULL OR
      (verification_status='SUSPENDED' AND visibility='PRIVATE' AND public_email IS NULL));
