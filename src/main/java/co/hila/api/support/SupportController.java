package co.hila.api.support;

import co.hila.api.identity.IdentityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SupportController {
  private final SupportService support;
  private final IdentityService identity;

  public SupportController(SupportService support, IdentityService identity) {
    this.support = support;
    this.identity = identity;
  }

  public record Submission(
      @NotNull UUID requestKey,
      @NotBlank @Pattern(regexp = "PETITION|COMPLAINT|CLAIM|DATA_QUERY|DATA_CLAIM") String kind,
      @NotBlank @Email @Size(max = 320) String email,
      @NotBlank @Size(max = 4000) String description,
      @NotNull @AssertTrue Boolean consent,
      @NotBlank @Size(max = 40) String policyVersion) {}

  public record Tracking(@NotBlank @Size(max = 100) String token) {}

  public record Update(
      @NotBlank @Pattern(regexp = "IN_PROGRESS|CLOSED") String status,
      LocalDate dueOn, @Size(max = 500) String extensionReason, @Size(max = 4000) String answer,
      @NotNull Integer revision) {}

  @PostMapping("/support/requests")
  public Map<String, Object> submit(@Valid @RequestBody Submission body, HttpServletRequest req) {
    identity.limit("support-ip", req.getRemoteAddr(), 20);
    identity.limit("support-email", identity.normalize(body.email()), 5);
    return support.submit(body);
  }

  @PostMapping("/support/tracking")
  public Map<String, Object> track(@Valid @RequestBody Tracking body, HttpServletRequest req) {
    identity.limit("tracking-ip", req.getRemoteAddr(), 100);
    return support.track(body.token());
  }

  @GetMapping("/admin/support/requests")
  public Map<String, Object> list(Authentication actor, @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return support.list(identity.active(actor.getName()), status, page, size);
  }

  @PatchMapping("/admin/support/requests/{id}")
  public Map<String, Object> update(Authentication actor, @PathVariable UUID id,
      @Valid @RequestBody Update body) {
    return support.update(identity.active(actor.getName()), id, body);
  }
}
