package co.hila.api.profiles;

import static co.hila.api.shared.MvpStore.*;

import co.hila.api.opportunities.OpportunityService;
import co.hila.api.shared.*;
import co.hila.api.shared.MvpRequests.ReasonRequest;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationClosure {
  private final Database db;
  private final ProfileService profiles;
  private final OpportunityService opportunities;

  public OrganizationClosure(Database db, ProfileService profiles, OpportunityService opportunities) {
    this.db = db;
    this.profiles = profiles;
    this.opportunities = opportunities;
  }

  public List<Map<String, Object>> solo(UUID user) {
    return db.jdbc.queryForList("""
        SELECT o.id,o.name FROM organizations o JOIN organization_memberships m ON o.id=m.organization_id
        JOIN roles r ON r.id=m.role_id
        WHERE m.user_id=? AND m.status='ACTIVE' AND r.code='ORG_OWNER' AND o.deleted_at IS NULL
          AND NOT EXISTS (SELECT 1 FROM organization_memberships other
            WHERE other.organization_id=o.id AND other.status='ACTIVE' AND other.user_id<>m.user_id)
        ORDER BY o.id
        """, user);
  }

  @Transactional
  public void close(UUID user, UUID org) {
    db.one("SELECT id FROM organizations WHERE id=? AND deleted_at IS NULL FOR UPDATE", org);
    profiles.member(user, org, true);
    if (!db.jdbc.queryForList("""
        SELECT user_id FROM organization_memberships
        WHERE organization_id=? AND user_id<>? AND status='ACTIVE'
        """, org, user).isEmpty())
      throw conflict("TEAM_NOT_EMPTY", "Hay más personas en el equipo. Revisa sus permisos antes de continuar.");

    if (!db.jdbc.queryForList("""
        SELECT a.id FROM applications a JOIN needs n ON a.need_id=n.id JOIN causes c ON c.id=n.cause_id
        WHERE c.organization_id=? AND a.commitment_status='CONFIRMED' LIMIT 1
        """, org).isEmpty())
      throw conflict("ORG_COMMITMENTS", "Hay personas con compromisos confirmados. Resuelve esas actividades antes de eliminar la organización.");

    for (UUID need : db.jdbc.queryForList("""
        SELECT n.id FROM needs n JOIN causes c ON c.id=n.cause_id
        WHERE c.organization_id=? AND n.status IN ('PUBLISHED','DRAFT') ORDER BY n.id
        """, UUID.class, org))
      opportunities.cancelNeed(user, need, new ReasonRequest("La organización cerró en Hila."));

    db.jdbc.update("UPDATE causes SET status='ARCHIVED' WHERE organization_id=?", org);
    db.jdbc.update("UPDATE profile_images SET state='DELETE_PENDING' WHERE organization_id=?", org);
    db.jdbc.update("DELETE FROM organization_memberships WHERE organization_id=?", org);
    db.jdbc.update("UPDATE organization_verifications SET reason=NULL WHERE organization_id=?", org);
    db.jdbc.update("""
        UPDATE organizations SET name='Organización eliminada', description=NULL, verification_context='',
          verification_status='SUSPENDED', visibility='PRIVATE', public_email=NULL, public_website=NULL,
          legal_identifier=NULL, status_reason=NULL, service_territory_id=NULL, deleted_at=now(), updated_at=now()
        WHERE id=?
        """, org);
    db.audit(user, "ORGANIZATION_DELETED", "ORGANIZATION", org);
  }
}
