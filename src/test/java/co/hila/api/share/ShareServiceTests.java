package co.hila.api.share;

import static org.junit.jupiter.api.Assertions.*;

import co.hila.api.shared.ApiFailure;
import co.hila.api.shared.Database;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"hila.outbox-delay=3600000", "hila.reminder-delay=3600000"})
class ShareServiceTests {
  @Autowired ShareService share;
  @Autowired Database db;

  private UUID person(String name, String visibility) {
    UUID id = UUID.randomUUID();
    db.jdbc.update(
        "INSERT INTO users(id,email,password_hash,display_name,status,adult_confirmed_at) VALUES (?,?,'x',?,'ACTIVE',now())",
        id,
        id + "@example.test",
        name);
    db.jdbc.update(
        "INSERT INTO volunteer_profiles(user_id,biography,preferred_modality,visibility) VALUES (?,?,'HYBRID',?)",
        id,
        "Una \"biografía\" & <script>",
        visibility);
    return id;
  }

  @Test
  void publicProfileHasAnEscapedPreviewAndAnImage() throws Exception {
    UUID id = person("Ana <b>\"Ruiz\"</b>", "PUBLIC");
    String tags = share.tags("volunteers", id);
    assertTrue(tags.contains("<title>Ana &lt;b&gt;&quot;Ruiz&quot;&lt;/b&gt; en Hila</title>"), tags);
    assertFalse(tags.contains("<script>") || tags.contains("<b>"), tags);
    assertTrue(tags.contains("/voluntarios/" + id + "\""), tags);
    assertTrue(tags.contains("/api/v1/share/volunteers/" + id + "/card.jpg?v="), tags);
    byte[] card = share.card("volunteers", id);
    var image = ImageIO.read(new ByteArrayInputStream(card));
    assertEquals(ShareCard.WIDTH, image.getWidth());
    assertEquals(ShareCard.HEIGHT, image.getHeight());
    assertTrue(card.length < 300_000, "WhatsApp descarta imágenes pesadas: " + card.length);
  }

  @Test
  void imageAddressChangesWithTheProfile() {
    UUID id = person("Ana", "PUBLIC");
    String before = share.tags("volunteers", id);
    db.jdbc.update("UPDATE volunteer_profiles SET profession='Docente' WHERE user_id=?", id);
    assertNotEquals(before.replaceAll("(?s).*card.jpg\\?v=(\\w+).*", "$1"),
        share.tags("volunteers", id).replaceAll("(?s).*card.jpg\\?v=(\\w+).*", "$1"));
  }

  @Test
  void hiddenProfilesHaveNoPreviewEvenIfTheImageWasReady() {
    UUID id = person("Ana", "PUBLIC");
    share.card("volunteers", id);
    db.jdbc.update("UPDATE volunteer_profiles SET visibility='PRIVATE' WHERE user_id=?", id);
    assertEquals(404, assertThrows(ApiFailure.class, () -> share.tags("volunteers", id)).status);
    assertEquals(404, assertThrows(ApiFailure.class, () -> share.card("volunteers", id)).status);
    assertEquals(404, assertThrows(ApiFailure.class, () -> share.card("users", id)).status);
  }

  @Test
  void datesMatchTheWebsite() {
    assertEquals(
        "Sáb. 24 oct. · 9:00 – 12:00",
        ShareService.when(Instant.parse("2026-10-24T14:00:00Z"), Instant.parse("2026-10-24T17:00:00Z")));
    assertEquals(
        "Sáb. 24 oct. · 22:00 – Dom. 25 oct. 1:00",
        ShareService.when(Instant.parse("2026-10-25T03:00:00Z"), Instant.parse("2026-10-25T06:00:00Z")));
  }

  @Test
  void everyThemePhotoExists() {
    for (var theme : ShareService.THEMES)
      for (String photo : theme.photos()) assertTrue(ShareCard.resource("fotos/" + photo + ".jpg").length > 0);
  }

  @Test
  void longWordsAreSplitToFit() {
    var card = new ShareCard("Hola", "x".repeat(400), "y".repeat(900), List.of(), new ShareCard.Panel(null, null, null, null));
    assertTrue(card.jpeg().length > 0);
  }
}
