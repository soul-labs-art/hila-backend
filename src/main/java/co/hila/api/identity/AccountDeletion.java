package co.hila.api.identity;

import static co.hila.api.shared.MvpStore.conflict;

import co.hila.api.shared.*;
import co.hila.api.profiles.OrganizationClosure;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountDeletion {
  private final Database db;
  private final IdentityService identity;
  private final OrganizationClosure organizations;

  public AccountDeletion(Database db, IdentityService identity, OrganizationClosure organizations) {
    this.db = db;
    this.identity = identity;
    this.organizations = organizations;
  }

  public List<Map<String, Object>> preview(UUID user) {
    return organizations.solo(user);
  }

  private void verify(UUID user, String password) {
    var account = db.one("SELECT password_hash FROM users WHERE id=? AND status='ACTIVE'", user);
    if (!identity.matchesPassword(password, (String) account.get("password_hash")))
      throw new ApiFailure(422, "PASSWORD_MISMATCH", "Comprueba tu contraseña actual.");
  }

  @Transactional
  public void closeOrganization(UUID user, UUID org, String password) {
    db.one("SELECT id FROM organizations WHERE id=? AND deleted_at IS NULL FOR UPDATE", org);
    db.one("SELECT id FROM users WHERE id=? FOR UPDATE", user);
    verify(user, password);
    organizations.close(user, org);
  }

  @Transactional
  public void close(UUID user, String password, Set<UUID> confirmedOrganizations) {

    // Serialize ownership changes with the same locks used by administration and team management.
    db.one("SELECT id FROM roles WHERE scope='PLATFORM' AND code='ADMIN' FOR UPDATE");
    db.jdbc.queryForList("""
        SELECT id FROM organizations WHERE id IN (
          SELECT organization_id FROM organization_memberships WHERE user_id=? AND status='ACTIVE')
        ORDER BY id FOR UPDATE
        """, user);
    var locked = db.one("SELECT email,password_hash,status FROM users WHERE id=? FOR UPDATE", user);
    if (!"ACTIVE".equals(locked.get("status")))
      throw new ApiFailure(401, "AUTHENTICATION_REQUIRED", "Inicia sesión de nuevo.");
    verify(user, password);

    if (identity.roles(user).contains("ADMIN") && db.jdbc.queryForList("""
        SELECT u.id FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
        WHERE u.id<>? AND u.status='ACTIVE' AND u.email_verified_at IS NOT NULL
          AND r.code='ADMIN' AND r.active
        """, user).isEmpty())
      throw conflict("LAST_ADMIN_REQUIRED", "Antes de eliminar tu cuenta, otro administrador debe quedar activo.");

    var solo = preview(user);
    if (solo.size() != confirmedOrganizations.size()
        || solo.stream().anyMatch(org -> !confirmedOrganizations.contains(org.get("id"))))
      throw conflict("ORGANIZATIONS_CHANGED", "El equipo cambió. Revisa las organizaciones antes de confirmar.");
    for (var org : solo) organizations.close(user, db.id(org, "id"));

    if (!db.jdbc.queryForList("""
        SELECT m.organization_id FROM organization_memberships m JOIN roles r ON r.id=m.role_id
        WHERE m.user_id=? AND m.status='ACTIVE' AND r.code='ORG_OWNER' AND NOT EXISTS (
          SELECT 1 FROM organization_memberships other JOIN users u ON u.id=other.user_id
          WHERE other.organization_id=m.organization_id AND other.user_id<>m.user_id
            AND other.role_id=m.role_id AND other.status='ACTIVE'
            AND u.status='ACTIVE' AND u.email_verified_at IS NOT NULL)
        """, user).isEmpty())
      throw conflict("LAST_OWNER_REQUIRED",
          "Asigna otra persona responsable en el equipo de cada organización antes de eliminar tu cuenta.");

    db.jdbc.queryForList("SELECT user_id FROM volunteer_profiles WHERE user_id=? FOR UPDATE", user);
    var commitments = db.jdbc.queryForList(
        "SELECT commitment_status FROM applications WHERE volunteer_id=? ORDER BY id FOR UPDATE",
        String.class, user);
    if (commitments.contains("CONFIRMED"))
      throw conflict("ACTIVE_COMMITMENT",
          "Tienes compromisos confirmados. Revisa Mi actividad para cancelarlos o solicita ayuda.");

    AccountSessions.revoke(db, user);
    db.jdbc.update("DELETE FROM account_tokens WHERE user_id=?", user);
    db.jdbc.update("DELETE FROM email_outbox WHERE lower(recipient_email)=lower(?) AND template_key NOT LIKE 'PQR_%'",
        locked.get("email"));
    db.jdbc.update("DELETE FROM notifications WHERE user_id=?", user);
    db.jdbc.update(
        "INSERT INTO consent_history(user_id,actor_id,consent_type,previous_enabled,enabled,"
            + "previous_document_version,document_version) SELECT user_id,user_id,consent_type,"
            + "true,false,document_version,document_version FROM consents WHERE user_id=? "
            + "AND consent_type='OPPORTUNITY_ALERTS' AND revoked_at IS NULL "
            + "ORDER BY accepted_at DESC,id DESC LIMIT 1",
        user);
    db.jdbc.update("UPDATE consents SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL", user);
    db.jdbc.update(
        "UPDATE organization_invitations SET status='CANCELLED',responded_at=now()"
            + " WHERE status='PENDING' AND (invited_by=? OR invited_user_id=?)",
        user, user);
    db.jdbc.update("DELETE FROM organization_memberships WHERE user_id=?", user);
    db.jdbc.update("DELETE FROM user_roles WHERE user_id=?", user);
    db.jdbc.update("""
        UPDATE applications SET status='WITHDRAWN',finished_at=now()
        WHERE volunteer_id=? AND status IN ('APPLIED','ACCEPTED') AND commitment_status='NOT_CONFIRMED'
        """, user);
    db.jdbc.update("UPDATE applications SET message=NULL, decision_reason=NULL, cancellation_reason=NULL WHERE volunteer_id=?", user);
    db.jdbc.update("UPDATE feedback SET comment=NULL WHERE author_user_id=? OR target_user_id=?", user, user);
    db.jdbc.update("""
        UPDATE participation_records SET notes=NULL WHERE application_id IN
        (SELECT id FROM applications WHERE volunteer_id=?)
        """, user);
    db.jdbc.update("UPDATE profile_images SET state='DELETE_PENDING' WHERE user_id=?", user);
    db.jdbc.update("DELETE FROM volunteer_skills WHERE volunteer_id=?", user);
    db.jdbc.update("DELETE FROM volunteer_availability WHERE volunteer_id=?", user);
    db.jdbc.update("DELETE FROM volunteer_service_areas WHERE volunteer_id=?", user);
    db.jdbc.update("DELETE FROM volunteer_resources WHERE volunteer_id=?", user);
    db.jdbc.update("""
        UPDATE volunteer_profiles SET visibility='PRIVATE', biography=NULL, profession=NULL,
          education_level=NULL, preferred_modality=NULL, email_opportunity_alerts=false,
          biography_affinity_enabled=false, cause_interests='{}', participation_types='{}',
          weekly_hours=NULL, participation_frequency=NULL, unavailable_from=NULL, unavailable_until=NULL,
          updated_at=now() WHERE user_id=?
        """, user);
    db.jdbc.update("""
        UPDATE users SET email=gen_random_uuid()::text || '@deleted.invalid', display_name='Cuenta eliminada',
          tree_color=NULL, password_hash='!', email_verified_at=NULL, status='SUSPENDED', deleted_at=now(), updated_at=now()
        WHERE id=?
        """, user);
    db.audit(user, "ACCOUNT_DELETED", "USER", user);
  }
}
