package co.hila.api.admin;

import co.hila.api.identity.IdentityService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PilotController {
  private final PilotService pilot;
  private final IdentityService identity;

  public PilotController(PilotService pilot, IdentityService identity) {
    this.pilot = pilot;
    this.identity = identity;
  }

  public record ReportRequest(@NotBlank @Size(max = 1000) String reason) {}
  public record ReportResolution(@NotBlank @Size(max = 1000) String resolution) {}

  @PostMapping("/needs/{needId}/reports")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(operationId = "reportOpportunity")
  public void report(Authentication actor, @PathVariable UUID needId, @Valid @RequestBody ReportRequest report) {
    pilot.report(identity.active(actor.getName()), needId, report.reason());
  }

  @GetMapping("/admin/opportunity-reports")
  @Operation(operationId = "listOpportunityReports")
  public Map<String, Object> reports(Authentication actor,
      @RequestParam(defaultValue = "OPEN") String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return pilot.reports(identity.active(actor.getName()), status, page, size);
  }

  @PutMapping("/admin/opportunity-reports/{reportId}/resolution")
  @Operation(operationId = "resolveOpportunityReport")
  public Map<String, Object> resolve(Authentication actor, @PathVariable UUID reportId,
      @Valid @RequestBody ReportResolution body) {
    return pilot.resolve(identity.active(actor.getName()), reportId, body.resolution());
  }

  @GetMapping("/admin/pilot-metrics")
  @Operation(operationId = "getPilotMetrics")
  public Map<String, Object> metrics(Authentication actor) {
    return pilot.metrics(identity.active(actor.getName()));
  }
}
