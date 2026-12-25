package co.hila.api.identity;

import co.hila.api.shared.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class IdentityController {
  final IdentityService service;

  final AccountSessions sessions;
  final AccountDeletion deletion;
  final String policyPublishedAt;

  public IdentityController(
      IdentityService service,
      AccountSessions sessions,
      AccountDeletion deletion,
      @Value("${hila.policy.published-at:}") String policyPublishedAt) {
    this.service = service;
    this.sessions = sessions;
    this.deletion = deletion;
    this.policyPublishedAt =
        policyPublishedAt.isBlank()
            ? null
            : Instant.parse(policyPublishedAt.strip()).toString();
  }

  public record Registration(
      @NotBlank @Size(max = 140) String displayName,
      @NotBlank @Email @Size(max = 320) String email,
      @NotNull @Size(min = 12, max = 128) String password,
      @NotNull @AssertTrue Boolean adultConfirmed,
      @NotNull @AssertTrue Boolean dataProcessingAccepted,
      @NotBlank String dataProcessingPolicyVersion) {}

  public record EmailRequest(@NotBlank @Email @Size(max = 320) String email) {}

  public record TokenRequest(@NotBlank @Size(max = 512) String token) {}

  public record Reset(
      @NotBlank @Size(max = 512) String token,
      @NotNull @Size(min = 12, max = 128) String password) {}

  public record Login(
      @NotBlank @Email @Size(max = 320) String email, @NotNull @Size(max = 128) String password) {}

  public record Name(@NotBlank @Size(max = 140) String displayName) {}

  @GetMapping("/auth/csrf")
  public Map<String, String> csrf(CsrfToken token) {
    return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
  }

  @GetMapping("/policies/current")
  public List<Map<String, Object>> policies() {
    return List.of(
        co.hila.api.shared.MvpStore.view(
            "type",
            "DATA_PROCESSING",
            "version",
            service.policyVersion(),
            "title",
            "Política de tratamiento de datos",
            "content",
            service.policyContent(),
            "publishedAt",
            policyPublishedAt),
        co.hila.api.shared.MvpStore.view(
            "type",
            "OPPORTUNITY_ALERTS",
            "version",
            service.policyVersion(),
            "title",
            "Avisos de oportunidades",
            "content",
            service.alertsContent(),
            "publishedAt",
            policyPublishedAt));
  }

  void limit(HttpServletRequest r, String target, String purpose, int max) {
    service.limit(purpose + "-ip", r.getRemoteAddr(), max);
    service.limit(purpose + "-target", target, max);
  }

  @PostMapping("/auth/registrations")
  public ResponseEntity<?> register(@Valid @RequestBody Registration r, HttpServletRequest req) {
    limit(req, service.normalize(r.email()), "register", 5);
    service.register(
        r.displayName(),
        r.email(),
        r.password(),
        r.adultConfirmed(),
        r.dataProcessingPolicyVersion());
    return ResponseEntity.accepted()
        .body(
            Map.of(
                "status",
                "VERIFICATION_REQUIRED",
                "message",
                "Revisa tu correo para continuar, si corresponde."));
  }

  @PostMapping("/auth/email-verifications")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void verify(@Valid @RequestBody TokenRequest r, HttpServletRequest req) {
    limit(req, service.hash(r.token()), "token", 10);
    service.consume(r.token(), "EMAIL_VERIFICATION", null);
  }

  @PostMapping("/auth/email-verification-requests")
  public ResponseEntity<?> resend(@Valid @RequestBody EmailRequest r, HttpServletRequest req) {
    limit(req, service.normalize(r.email()), "email", 5);
    service.request(r.email(), "EMAIL_VERIFICATION");
    return ResponseEntity.accepted()
        .body(Map.of("message", "Si corresponde, recibirás un correo."));
  }

  @PostMapping("/auth/password-reset-requests")
  public ResponseEntity<?> requestReset(
      @Valid @RequestBody EmailRequest r, HttpServletRequest req) {
    limit(req, service.normalize(r.email()), "email", 5);
    service.request(r.email(), "PASSWORD_RESET");
    return ResponseEntity.accepted()
        .body(Map.of("message", "Si corresponde, recibirás un correo."));
  }

  @PostMapping("/auth/password-resets")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reset(@Valid @RequestBody Reset r, HttpServletRequest req) {
    limit(req, service.hash(r.token()), "token", 10);
    service.consume(r.token(), "PASSWORD_RESET", r.password());
  }

  @PostMapping("/auth/sessions")
  public Map<String, Object> login(
      @Valid @RequestBody Login r, HttpServletRequest req, HttpServletResponse res) {
    limit(req, service.normalize(r.email()), "login", 10);
    UUID id = sessions.login(r.email(), r.password(), req, res);
    service.sessionCreated(id);
    return service.me(id);
  }

  @DeleteMapping("/auth/sessions/current")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(HttpServletRequest req, HttpServletResponse res) {
    sessions.logout(req, res);
  }

  @GetMapping("/me")
  public Map<String, Object> me(Authentication a) {
    return service.me(service.active(a.getName()));
  }

  @PatchMapping("/me")
  public Map<String, Object> update(Authentication a, @Valid @RequestBody Name r) {
    UUID id = service.active(a.getName());
    return service.rename(id, r.displayName());
  }

  @GetMapping("/me/consents")
  public List<Map<String, Object>> consents(Authentication a) {
    return service.consents(service.active(a.getName()));
  }

  public record Deletion(@NotBlank @Size(max = 128) String password, @NotNull @AssertTrue Boolean confirm,
      @NotNull Set<@NotNull UUID> organizationIds) {}

  @GetMapping("/me/account-deletion")
  public List<Map<String,Object>> previewDeletion(Authentication a) {
    return deletion.preview(service.active(a.getName()));
  }

  public record OrganizationDeletion(@NotBlank @Size(max = 128) String password,
      @NotNull @AssertTrue Boolean confirm) {}

  @PostMapping("/organizations/{id}/deletion")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteOrganization(Authentication a, @PathVariable UUID id,
      @Valid @RequestBody OrganizationDeletion body) {
    UUID user = service.active(a.getName());
    service.limit("organization-deletion", user.toString(), 5);
    deletion.closeOrganization(user, id, body.password());
  }

  @PostMapping("/me/account-deletion")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteAccount(Authentication a, @Valid @RequestBody Deletion body,
      HttpServletRequest request, HttpServletResponse response) {
    UUID user = service.active(a.getName());
    service.limit("account-deletion", user.toString(), 5);
    deletion.close(user, body.password(), body.organizationIds());
    sessions.logout(request, response);
  }
}
