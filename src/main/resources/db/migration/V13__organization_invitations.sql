CREATE TABLE organization_invitations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  organization_id uuid NOT NULL REFERENCES organizations(id),
  invited_user_id uuid NOT NULL REFERENCES users(id),
  invited_by uuid NOT NULL REFERENCES users(id),
  role_id uuid NOT NULL REFERENCES roles(id),
  status varchar(12) NOT NULL DEFAULT 'PENDING'
    CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  responded_at timestamptz,
  CONSTRAINT organization_invitation_response_consistency CHECK
    ((status = 'PENDING' AND responded_at IS NULL) OR (status <> 'PENDING' AND responded_at IS NOT NULL))
);

CREATE UNIQUE INDEX uq_pending_organization_invitation
  ON organization_invitations (organization_id, invited_user_id)
  WHERE status = 'PENDING';

CREATE INDEX ix_organization_invitations_recipient
  ON organization_invitations (invited_user_id, created_at DESC)
  WHERE status = 'PENDING';
