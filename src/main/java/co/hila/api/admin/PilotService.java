package co.hila.api.admin;

import static co.hila.api.shared.MvpStore.*;

import co.hila.api.profiles.ProfileService;
import co.hila.api.shared.*;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PilotService {
  private final MvpStore store;
  private final Database db;
  private final ProfileService profiles;

  public PilotService(MvpStore store, ProfileService profiles) {
    this.store = store;
    this.db = store.db;
    this.profiles = profiles;
  }

  @Transactional
  public void report(UUID actor, UUID need, String reason) {
    // Allow reporting an opportunity already seen, even if it has since closed.
    db.one(
        """
        SELECT n.id FROM needs n JOIN causes c ON c.id=n.cause_id
        JOIN organizations o ON o.id=c.organization_id
        WHERE n.id=? AND n.published_at IS NOT NULL AND o.verification_status='APPROVED'
        """, need);
    var added = db.jdbc.queryForList(
        """
        INSERT INTO opportunity_reports(need_id,reporter_id,reason)
        VALUES (?,?,?) ON CONFLICT (need_id,reporter_id) DO NOTHING RETURNING id
        """, UUID.class, need, actor, reason.trim());
    if (!added.isEmpty()) db.audit(actor, "NEED_REPORTED", "NEED", need);
  }

  public Map<String, Object> reports(UUID actor, String status, int page, int size) {
    profiles.admin(actor);
    filterValue(status, "OPEN", "RESOLVED");
    var filter = new Filter("""
        SELECT r.*,n.title AS need_title FROM opportunity_reports r JOIN needs n ON n.id=r.need_id
        """);
    if ("OPEN".equals(status)) filter.add("r.resolved_at IS NULL");
    if ("RESOLVED".equals(status)) filter.add("r.resolved_at IS NOT NULL");
    return store.page(filter, "r.created_at DESC,r.id DESC", page, size, this::reportView);
  }

  @Transactional
  public Map<String, Object> resolve(UUID actor, UUID report, String resolution) {
    profiles.admin(actor);
    var item = db.one("SELECT * FROM opportunity_reports WHERE id=? FOR UPDATE", report);
    if (item.get("resolved_at") == null) {
      db.jdbc.update("""
          UPDATE opportunity_reports SET resolved_at=now(),resolved_by=?,resolution=? WHERE id=?
          """, actor, resolution.trim(), report);
      db.audit(actor, "NEED_REPORT_RESOLVED", "NEED", (UUID) item.get("need_id"));
    }
    return reportView(db.one("""
        SELECT r.*,n.title AS need_title FROM opportunity_reports r JOIN needs n ON n.id=r.need_id
        WHERE r.id=?
        """, report));
  }

  private Map<String, Object> reportView(Map<String, Object> row) {
    return fields(row, "id", "needId", "needTitle", "reason", "createdAt", "resolvedAt", "resolution");
  }

  public Map<String, Object> metrics(UUID actor) {
    profiles.admin(actor);
    return fields(db.one("""
        WITH eligible AS (
          SELECT id,published_at,slots_required FROM needs
          WHERE published_at IS NOT NULL AND status IN ('PUBLISHED','CLOSED')
        ), commitments AS (
          SELECT e.id,count(a.id) AS filled,min(a.confirmed_at) AS first_confirmed
          FROM eligible e LEFT JOIN applications a ON a.need_id=e.id
            AND a.commitment_status IN ('CONFIRMED','COMPLETED','NO_SHOW') GROUP BY e.id
        ), attendance AS (
          SELECT p.attendance FROM participation_records p JOIN applications a ON a.id=p.application_id
          JOIN eligible e ON e.id=a.need_id
        )
        SELECT count(*) AS opportunities,coalesce(sum(e.slots_required),0) AS offered_slots,
          coalesce(sum(c.filled),0) AS filled_slots,
          round(avg(extract(epoch FROM c.first_confirmed-e.published_at)/60)) AS mean_minutes_to_first_confirmation,
          (SELECT count(*) FROM attendance WHERE attendance='COMPLETED') AS attended,
          (SELECT count(*) FROM attendance) AS attendance_records
        FROM eligible e JOIN commitments c ON c.id=e.id
        """), "opportunities", "offeredSlots", "filledSlots", "meanMinutesToFirstConfirmation",
        "attended", "attendanceRecords");
  }
}
