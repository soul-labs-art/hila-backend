package co.hila.api.notifications;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class MailContentTests {
  private final MailContent content =
      new MailContent(
          "Se canceló un compromiso",
          "Se canceló un compromiso",
          "Consulta el detalle.",
          Map.of("Actividad", "<img src=x> {{footer}} & huerta"),
          "Ver el detalle",
          "https://hila.example.test/actividad?a=1&b=2",
          List.of("Una nota."),
          null);

  @Test
  void escapesUserTextAndLeavesNoPlaceholders() {
    String html = content.html();
    assertFalse(html.contains("<img src=x>"));
    assertTrue(html.contains("&lt;img src=x&gt; {{footer}} &amp; huerta"));
    assertTrue(html.contains("href=\"https://hila.example.test/actividad?a=1&amp;b=2\""));
    assertFalse(html.contains("{{body}}") || html.contains("{{heading}}") || html.contains("{{subject}}"));
    assertFalse(html.contains("src=\"http"), "Las imágenes no deben pedirse a un servidor");
  }

  @Test
  void plainTextCarriesTheSameInformation() {
    String plain = content.plain();
    for (String part : List.of(content.heading(), content.text(), "Actividad: <img", content.url(), "Una nota."))
      assertTrue(plain.contains(part), part);
  }

  @Test
  void messageIncludesBothVersionsAndInlineImages() throws Exception {
    var message = new JavaMailSenderImpl().createMimeMessage();
    content.writeTo(message, "Hila <hila@example.test>", "persona@example.test");
    var out = new ByteArrayOutputStream();
    message.writeTo(out);
    String raw = out.toString(StandardCharsets.UTF_8);
    assertEquals("Se canceló un compromiso", message.getSubject());
    for (String part : List.of("text/plain", "text/html", "Content-ID: <hila>", "Content-ID: <jardin>"))
      assertTrue(raw.contains(part), part);
    assertTrue(raw.length() < 200_000, "El mensaje debe ser liviano: " + raw.length());
  }
}
