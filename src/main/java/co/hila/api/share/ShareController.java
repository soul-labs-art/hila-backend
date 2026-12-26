package co.hila.api.share;

import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

/** Vista previa de enlaces. La consulta el servidor web al entregar la página, no la aplicación. */
@RestController
@RequestMapping("/api/v1/share/{kind}/{id}")
public class ShareController {
  private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);
  private final ShareService service;

  public ShareController(ShareService service) {
    this.service = service;
  }

  @Hidden
  @GetMapping
  public ResponseEntity<String> tags(@PathVariable String kind, @PathVariable UUID id) {
    return ResponseEntity.ok().contentType(HTML).body(service.tags(kind, id));
  }

  @Hidden
  @GetMapping("/card.jpg")
  public ResponseEntity<byte[]> card(@PathVariable String kind, @PathVariable UUID id) {
    return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(service.card(kind, id));
  }
}
