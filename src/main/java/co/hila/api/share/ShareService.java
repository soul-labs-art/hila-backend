package co.hila.api.share;

import co.hila.api.media.ImageService;
import co.hila.api.opportunities.OpportunityService;
import co.hila.api.profiles.ProfileService;
import co.hila.api.share.ShareCard.Detail;
import co.hila.api.share.ShareCard.Icon;
import co.hila.api.shared.ApiFailure;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/** Vista previa de los enlaces públicos. Solo usa datos que cualquier persona ya puede ver en Hila. */
@Service
public class ShareService {
  /** Todo lo que aparece en la vista previa. Si algo cambia, cambia la dirección de la imagen. */
  record Preview(
      String path,
      String heading,
      String description,
      String label,
      String title,
      String text,
      List<Detail> details,
      String photo,
      UUID cover,
      UUID avatar,
      String initials,
      Color tone) {}

  private static final Locale SPANISH = Locale.forLanguageTag("es-CO");
  private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
  private static final int CACHED_CARDS = 100;

  private final ProfileService profiles;
  private final OpportunityService needs;
  private final ImageService images;
  private final String origin;
  private final Map<String, byte[]> cards =
      Collections.synchronizedMap(
          new LinkedHashMap<>(16, .75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
              return size() > CACHED_CARDS;
            }
          });

  public ShareService(
      ProfileService profiles,
      OpportunityService needs,
      ImageService images,
      @Value("${hila.web-origin}") String origin) {
    this.profiles = profiles;
    this.needs = needs;
    this.images = images;
    this.origin = origin;
  }

  /** Etiquetas para el `head` de la página. */
  public String tags(String kind, UUID id) {
    var preview = preview(kind, id);
    String image = origin + "/api/v1/share/" + kind + "/" + id + "/card.jpg?v=" + version(preview);
    return """
        <title>%1$s</title>
        <meta name="description" content="%2$s" />
        <meta property="og:site_name" content="Hila" />
        <meta property="og:locale" content="es_CO" />
        <meta property="og:type" content="website" />
        <meta property="og:url" content="%3$s" />
        <meta property="og:title" content="%1$s" />
        <meta property="og:description" content="%2$s" />
        <meta property="og:image" content="%4$s" />
        <meta property="og:image:type" content="image/jpeg" />
        <meta property="og:image:width" content="%5$d" />
        <meta property="og:image:height" content="%6$d" />
        <meta property="og:image:alt" content="%7$s" />
        <meta name="twitter:card" content="summary_large_image" />
        """
        .formatted(
            escape(preview.heading()),
            escape(preview.description()),
            escape(origin + preview.path()),
            escape(image),
            ShareCard.WIDTH,
            ShareCard.HEIGHT,
            escape("Invitación de Hila: " + preview.title()));
  }

  public byte[] card(String kind, UUID id) {
    // La visibilidad se comprueba siempre, aunque la imagen ya esté lista.
    var preview = preview(kind, id);
    String key = version(preview);
    byte[] ready = cards.get(key);
    if (ready != null) return ready;
    byte[] cover = stored(preview.cover()), avatar = stored(preview.avatar());
    byte[] photo = preview.photo() == null ? cover : ShareCard.resource("fotos/" + preview.photo() + ".jpg");
    byte[] card =
        new ShareCard(
                preview.label(),
                preview.title(),
                preview.text(),
                preview.details(),
                new ShareCard.Panel(photo, avatar, preview.initials(), preview.tone()))
            .jpeg();
    // Si el almacenamiento falló, la próxima consulta lo intenta de nuevo.
    if ((preview.cover() == null || cover != null) && (preview.avatar() == null || avatar != null))
      cards.put(key, card);
    return card;
  }

  Preview preview(String kind, UUID id) {
    return switch (kind) {
      case "volunteers" -> volunteer(profiles.publicVolunteer(id));
      case "organizations" -> organization(profiles.publicOrg(id));
      case "needs" -> need(needs.getPublicNeed(id));
      default -> throw ApiFailure.missing();
    };
  }

  private Preview volunteer(Map<String, Object> person) {
    String name = text(person, "displayName"), biography = text(person, "biography");
    String profession = text(person, "profession");
    return new Preview(
        "/voluntarios/" + person.get("id"),
        name + " en Hila",
        summary("Persona voluntaria", profession, biography),
        "Te invitan a conocer a",
        name,
        biography,
        List.of(
            profession.isEmpty()
                ? new Detail(Icon.PERSON, "Persona voluntaria")
                : new Detail(Icon.TAG, profession)),
        null,
        imageId(person, "cover"),
        imageId(person, "avatar"),
        initials(name),
        tone(name));
  }

  private Preview organization(Map<String, Object> org) {
    String name = text(org, "name"), description = text(org, "description");
    String type = "COLLECTIVE".equals(org.get("organizationType")) ? "Colectivo" : "Organización";
    var details = new ArrayList<Detail>();
    details.add(new Detail(Icon.PEOPLE, type));
    String territory = org.get("serviceTerritory") instanceof Map<?, ?> t ? String.valueOf(t.get("name")) : "";
    if (!territory.isEmpty()) details.add(new Detail(Icon.PIN, territory));
    return new Preview(
        "/organizaciones/" + org.get("id"),
        name + " en Hila",
        summary(type, territory, description),
        "Te invitan a conocer a",
        name,
        description,
        details,
        null,
        imageId(org, "cover"),
        imageId(org, "avatar"),
        initials(name),
        tone(name));
  }

  private Preview need(Map<String, Object> need) {
    String title = text(need, "title"), organization = text((Map<?, ?>) need.get("organization"), "name");
    var starts = instant(need.get("startsAt"));
    var ends = instant(need.get("endsAt"));
    String when = when(starts, ends), where = where(need);
    int slots = ((Number) need.get("slotsAvailable")).intValue();
    boolean open = "PUBLISHED".equals(need.get("status")) && starts.isAfter(Instant.now());
    return new Preview(
        "/explorar/" + need.get("id"),
        title,
        summary(
            when,
            where,
            !open
                ? "Ya no recibe postulaciones"
                : slots == 0 ? "Cupos completos" : slots == 1 ? "1 cupo disponible" : slots + " cupos disponibles",
            "Convoca " + organization),
        open ? "Te invitan a participar" : "Actividad en Hila",
        title,
        null,
        List.of(
            new Detail(Icon.CALENDAR, when), new Detail(Icon.PIN, where), new Detail(Icon.PEOPLE, organization)),
        photo(need),
        null,
        null,
        null,
        null);
  }

  private String where(Map<String, Object> need) {
    if ("REMOTE".equals(need.get("modality"))) return "Desde donde estés (remoto)";
    String label = text(need, "publicLocationLabel");
    String area =
        need.get("territoryId") instanceof UUID territory
            ? String.valueOf(profiles.territory(territory).get("name"))
            : "";
    if (label.isEmpty()) return area.isEmpty() ? "Lugar por confirmar" : area;
    return area.isEmpty() || label.toLowerCase(SPANISH).contains(area.toLowerCase(SPANISH))
        ? label
        : label + " · " + area;
  }

  /** «Sáb. 24 oct. · 9:00 – 12:00», igual que en la página. */
  static String when(Instant startsAt, Instant endsAt) {
    var starts = startsAt.atZone(BOGOTA);
    var ends = endsAt.atZone(BOGOTA);
    var clock = DateTimeFormatter.ofPattern("H:mm");
    String close = clock.format(ends);
    if (!starts.toLocalDate().equals(ends.toLocalDate())) close = day(ends) + " " + close;
    return day(starts) + " · " + clock.format(starts) + " – " + close;
  }

  private static String day(ZonedDateTime date) {
    String week = DateTimeFormatter.ofPattern("EEE", SPANISH).format(date).replace(".", "");
    String month = DateTimeFormatter.ofPattern("MMM", SPANISH).format(date).replace(".", "");
    return Character.toUpperCase(week.charAt(0)) + week.substring(1) + ". " + date.getDayOfMonth() + " " + month + ".";
  }

  /** Mismas reglas que `needPhoto` en hila-frontend: la tarjeta lleva la foto que se ve en la página. */
  static String photo(Map<String, Object> need) {
    String skills =
        ((List<?>) need.get("skills"))
            .stream()
                .map(item -> text((Map<?, ?>) ((Map<?, ?>) item).get("skill"), "name"))
                .collect(Collectors.joining(" "));
    String words = (need.get("title") + " " + need.get("summary") + " " + skills).toLowerCase(SPANISH);
    int turn = need.get("id").toString().chars().sum();
    for (var theme : THEMES)
      if (java.util.regex.Pattern.compile(theme.words()).matcher(words).find())
        return theme.photos().get(turn % theme.photos().size());
    throw new IllegalStateException("The last theme matches any text");
  }

  record Theme(String words, List<String> photos) {}

  static final List<Theme> THEMES =
      List.of(
          new Theme(
              "huerta|siembra|cultiv|compost|semilla|árbol|jardin",
              List.of("huerta-comunitaria-invernaderos", "manos-plantulas-parterre", "manos-siembra-tierra")),
          new Theme(
              "lectura|libro|biblioteca|relato|escritura|tarea|escolar|memoria",
              List.of("biblioteca-libro-manos", "lectura-libro-manos")),
          new Theme("cocina|alimento|comida|almuerzo|mesa", List.of("mesa-compartida")),
          new Theme(
              "fotograf|cartograf|mural|barrial|barrio|reciclaj",
              List.of("fachadas-colores-medellin", "ladera-barrio-medellin", "tejados-ladera")),
          new Theme(
              "",
              List.of(
                  "valle-aburra-panoramica",
                  "montanas-antioquia-verde",
                  "ladera-bruma-medellin",
                  "tejados-ladera")));

  private byte[] stored(UUID image) {
    if (image == null) return null;
    try {
      return images.read(image, null);
    } catch (Exception unavailable) {
      return null;
    }
  }

  private static UUID imageId(Map<String, Object> profile, String slot) {
    return profile.get(slot) instanceof Map<?, ?> image ? (UUID) image.get("id") : null;
  }

  private static Instant instant(Object value) {
    if (value instanceof OffsetDateTime date) return date.toInstant();
    if (value instanceof java.sql.Timestamp date) return date.toInstant();
    throw new IllegalStateException("Unexpected date value: " + value);
  }

  private static String text(Map<?, ?> source, String key) {
    return source.get(key) instanceof String value ? value.strip().replaceAll("\\s+", " ") : "";
  }

  private static String summary(String... parts) {
    String all = Arrays.stream(parts).filter(part -> !part.isBlank()).collect(Collectors.joining(" · "));
    if (all.length() <= 200) return all;
    int space = all.lastIndexOf(' ', 199);
    return all.substring(0, space > 100 ? space : all.offsetByCodePoints(0, 100)) + "…";
  }

  static String initials(String name) {
    return Arrays.stream(name.split(" "))
        .filter(part -> !part.isEmpty())
        .limit(2)
        .map(part -> part.substring(0, part.offsetByCodePoints(0, 1)).toUpperCase(SPANISH))
        .collect(Collectors.joining());
  }

  /** El mismo color que tiene el círculo de iniciales en la página. */
  private static Color tone(String name) {
    return List.of(ShareCard.CLAY, ShareCard.PLUM, ShareCard.SAGE, ShareCard.SUN).get(name.chars().sum() % 4);
  }

  private static String version(Preview preview) {
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256").digest(preview.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, 8);
    } catch (java.security.NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private static String escape(String value) {
    return HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name());
  }
}
