package co.hila.api.notifications;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.web.util.HtmlUtils;

/**
 * Contenido de un correo de Hila. Se envía con diseño y con una versión en texto que dice lo mismo.
 * Las imágenes viajan dentro del mensaje, así que abrirlo no consulta ningún servidor.
 */
public record MailContent(
    String subject,
    String heading,
    String text,
    Map<String, String> details,
    String action,
    String url,
    List<String> notes,
    Link preferences) {

  public record Link(String label, String url) {}

  private static final String LAYOUT = read("mail/layout.html");
  private static final String ABOUT =
      "Hila conecta a personas voluntarias con organizaciones y colectivos de Medellín y el Valle de"
          + " Aburrá.";

  public void writeTo(MimeMessage message, String from, String to) throws MessagingException {
    var helper =
        new MimeMessageHelper(
            message,
            MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
            StandardCharsets.UTF_8.name());
    helper.setFrom(from);
    helper.setTo(to);
    helper.setSubject(subject);
    helper.setText(plain(), html());
    helper.addInline("hila", new ClassPathResource("mail/hila.png"), "image/png");
    helper.addInline("jardin", new ClassPathResource("mail/jardin.jpg"), "image/jpeg");
  }

  String plain() {
    var out = new StringBuilder(heading).append("\n\n").append(text).append('\n');
    if (!details.isEmpty()) out.append('\n');
    details.forEach((name, value) -> out.append(name).append(": ").append(value).append('\n'));
    out.append('\n').append(action).append(":\n").append(url).append('\n');
    if (!notes.isEmpty()) out.append('\n').append(String.join("\n", notes)).append('\n');
    if (preferences != null)
      out.append('\n').append(preferences.label()).append(":\n").append(preferences.url()).append('\n');
    return out.append("\n--\n").append(ABOUT).append('\n').toString();
  }

  String html() {
    String rows =
        details.entrySet().stream()
            .map(
                item ->
                    "<tr><td style=\"padding:5px 0\"><span style=\"display:block;font-size:13px;color:#665951\">"
                        + escape(item.getKey())
                        + "</span><strong style=\"font-weight:600;word-break:break-word\">"
                        + escape(item.getValue())
                        + "</strong></td></tr>")
            .collect(Collectors.joining());
    String link = escape(url);
    String body =
        "<p style=\"margin:0 0 20px\">" + escape(text) + "</p>"
            + (rows.isEmpty()
                ? ""
                : "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                    + " bgcolor=\"#f7eadf\" style=\"background:#f7eadf;border-radius:12px;margin:0 0 24px\"><tr><td"
                    + " style=\"padding:11px 18px\"><table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\""
                    + " border=\"0\" style=\"font-size:15px;line-height:1.45\">"
                    + rows
                    + "</table></td></tr></table>")
            + "<table class=\"cta\" role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
            + " style=\"margin:0 0 20px\"><tr><td align=\"center\" bgcolor=\"#8c402e\" style=\"background:#8c402e;"
            + "border-radius:12px\"><a href=\"" + link + "\" style=\"display:inline-block;padding:15px 28px;"
            + "font-size:16px;line-height:1.3;font-weight:600;color:#fffaf3;text-decoration:none;border-radius:12px\">"
            + escape(action) + "</a></td></tr></table>"
            + notes.stream()
                .map(note -> "<p style=\"margin:0 0 6px;font-size:14px;color:#665951\">" + escape(note) + "</p>")
                .collect(Collectors.joining())
            // Los enlaces privados solo existen en el correo; a los demás se llega también desde Hila.
            + (!url.contains("#token=")
                ? ""
                : "<p style=\"margin:18px 0 0;padding:16px 0 0;border-top:1px solid #ead9ca;font-size:13px;color:#665951\">"
            + "Si el botón no abre, copia este enlace en tu navegador:<br><a href=\"" + link
            + "\" style=\"color:#8c402e;word-break:break-all\">" + link + "</a></p>");
    String footer =
        ABOUT
            + (preferences == null
                ? ""
                : "<br><a href=\"" + escape(preferences.url()) + "\" style=\"color:#8c402e\">"
                    + escape(preferences.label()) + "</a>");
    // El contenido variable entra al final: así un texto con llaves no se confunde con la plantilla.
    return LAYOUT
        .replace("{{subject}}", escape(subject))
        .replace("{{preview}}", escape(text))
        .replace("{{heading}}", escape(heading))
        .replace("{{footer}}", footer)
        .replace("{{body}}", body);
  }

  private static String escape(String value) {
    return HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name());
  }

  private static String read(String path) {
    try {
      return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
