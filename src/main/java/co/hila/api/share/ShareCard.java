package co.hila.api.share;

import java.awt.*;
import java.awt.font.TextAttribute;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Imagen de invitación que muestran WhatsApp y las redes al compartir un enlace. A la izquierda va
 * el texto; a la derecha, la foto de ambiente, o la portada y el retrato del perfil.
 */
record ShareCard(String label, String title, String text, List<Detail> details, Panel panel) {
  enum Icon {
    PIN,
    CALENDAR,
    PERSON,
    PEOPLE,
    TAG
  }

  record Detail(Icon icon, String text) {}

  /** `photo` y `avatar` pueden faltar. Sin retrato se usan las iniciales; `initials` nulo lo omite. */
  record Panel(byte[] photo, byte[] avatar, String initials, Color tone) {}

  static final int WIDTH = 1200, HEIGHT = 630;
  static final Color CLAY = new Color(0x8c402e),
      PLUM = new Color(0x5e3a50),
      SAGE = new Color(0x83907a),
      SUN = new Color(0xe6a93f),
      INK = new Color(0x2e2623);
  private static final Color LINEN = new Color(0xf6ebdd),
      PAPER = new Color(0xfffaf3),
      MUTED = new Color(0x665951),
      SOFT_CLAY = new Color(0xf3dccd);
  private static final int LEFT = 64, TEXT_WIDTH = 616, PANEL = 740;
  private static final int TOP = 146, BOTTOM = 582;
  private static final Font TITLE = font("titulo"), BODY = font("texto"), STRONG = font("texto-fuerte");
  private static final BufferedImage LOGO = image(resource("hila.png")), BRANCH = image(resource("rama.png"));

  byte[] jpeg() {
    var canvas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    var g = canvas.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.setColor(LINEN);
      g.fillRect(0, 0, WIDTH, HEIGHT);
      paintPanel(g);
      int logo = 54;
      g.drawImage(LOGO, LEFT, 56, LOGO.getWidth() * logo / LOGO.getHeight(), logo, null);
      paintText(g);
    } finally {
      g.dispose();
    }
    return encode(canvas);
  }

  private void paintText(Graphics2D g) {
    var labelFont = STRONG.deriveFont(28f);
    var bodyFont = BODY.deriveFont(30f);
    int labelHeight = 44, line = 40, row = 50;
    var paragraph = text == null || text.isBlank() ? List.<String>of() : wrap(g, text, bodyFont, TEXT_WIDTH, 3);
    int below = (paragraph.isEmpty() ? 0 : 20 + paragraph.size() * line)
        + (details.isEmpty() ? 0 : 26 + details.size() * row);
    int room = BOTTOM - TOP - labelHeight - below;
    float size = 70;
    List<String> lines;
    while (true) {
      lines = wrap(g, title, TITLE.deriveFont(size), TEXT_WIDTH, Integer.MAX_VALUE);
      if (lines.size() <= 3 && lines.size() * size * 1.1f <= room) break;
      if (size <= 44) {
        lines = wrap(g, title, TITLE.deriveFont(size), TEXT_WIDTH, Math.max(1, (int) (room / (size * 1.1f))));
        break;
      }
      size -= 2;
    }
    // Reparte las palabras para que la última línea no quede con una sola.
    var titleFont = TITLE.deriveFont(size);
    for (int width = TEXT_WIDTH - 20; width >= TEXT_WIDTH / 2; width -= 20) {
      var balanced = wrap(g, title, titleFont, width, Integer.MAX_VALUE);
      if (balanced.size() > lines.size() || !String.join(" ", balanced).equals(title.strip().replaceAll("\\s+", " "))) break;
      lines = balanced;
    }
    float leading = size * 1.1f;
    float y = TOP + (BOTTOM - TOP - labelHeight - below - lines.size() * leading) / 2;
    g.setFont(labelFont);
    g.setColor(PLUM);
    g.drawString(label, LEFT, y + 28);
    y += labelHeight;
    g.setFont(titleFont);
    g.setColor(CLAY);
    for (String part : lines) {
      g.drawString(part, LEFT, y + size * .92f);
      y += leading;
    }
    g.setFont(bodyFont);
    if (!paragraph.isEmpty()) {
      y += 20;
      g.setColor(MUTED);
      for (String part : paragraph) {
        g.drawString(part, LEFT, y + 30);
        y += line;
      }
    }
    if (!details.isEmpty()) y += 26;
    for (Detail detail : details) {
      paintIcon(g, detail.icon(), LEFT, y + 6);
      g.setColor(INK);
      g.drawString(fit(g, detail.text(), bodyFont, TEXT_WIDTH - 50), LEFT + 50, y + 33);
      y += row;
    }
  }

  private void paintPanel(Graphics2D g) {
    int width = WIDTH - PANEL;
    var photo = image(panel.photo());
    var clip = g.getClip();
    g.setClip(PANEL, 0, width, HEIGHT);
    if (photo != null) cover(g, photo, PANEL, 0, width, HEIGHT);
    else {
      g.setColor(SOFT_CLAY);
      g.fillRect(PANEL, 0, width, HEIGHT);
      g.drawImage(BRANCH, PANEL - 130, HEIGHT - 236, null);
    }
    g.setClip(clip);
    if (panel.initials() == null) return;
    int size = 296, x = PANEL + (width - size) / 2, y = photo == null ? 118 : (HEIGHT - size) / 2;
    g.setColor(PAPER);
    g.fill(new Ellipse2D.Float(x - 12, y - 12, size + 24, size + 24));
    var circle = new Ellipse2D.Float(x, y, size, size);
    var avatar = image(panel.avatar());
    if (avatar != null) {
      // Un relleno con textura conserva el borde suave; un recorte lo deja dentado.
      var face = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
      var f = face.createGraphics();
      f.setRenderingHints(g.getRenderingHints());
      f.setColor(PAPER);
      f.fillRect(0, 0, size, size);
      cover(f, avatar, 0, 0, size, size);
      f.dispose();
      g.setPaint(new TexturePaint(face, new Rectangle(x, y, size, size)));
      g.fill(circle);
      return;
    }
    g.setColor(panel.tone());
    g.fill(circle);
    var font = TITLE.deriveFont(118f);
    g.setFont(font);
    g.setColor(panel.tone().equals(SUN) ? INK : PAPER);
    var shape = font.createGlyphVector(g.getFontRenderContext(), panel.initials());
    var box = shape.getVisualBounds();
    g.drawGlyphVector(
        shape, (float) (x + size / 2f - box.getCenterX()), (float) (y + size / 2f - box.getCenterY()));
  }

  private static void cover(Graphics2D g, BufferedImage source, int x, int y, int width, int height) {
    double scale = Math.max((double) width / source.getWidth(), (double) height / source.getHeight());
    int w = (int) Math.ceil(source.getWidth() * scale), h = (int) Math.ceil(source.getHeight() * scale);
    g.drawImage(source, x + (width - w) / 2, y + (height - h) / 2, w, h, null);
  }

  /** Iconos de línea sobre una cuadrícula de 32 px. */
  private static void paintIcon(Graphics2D g, Icon icon, float x, float y) {
    var draw = (Graphics2D) g.create();
    draw.translate(x, y);
    draw.setColor(CLAY);
    draw.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    var path = new Path2D.Float();
    switch (icon) {
      case PIN -> {
        path.moveTo(16, 30);
        path.curveTo(9, 22, 5, 17, 5, 12.5);
        path.curveTo(5, 6, 10, 2, 16, 2);
        path.curveTo(22, 2, 27, 6, 27, 12.5);
        path.curveTo(27, 17, 23, 22, 16, 30);
        path.closePath();
        path.append(new Ellipse2D.Float(12, 8.5f, 8, 8), false);
      }
      case CALENDAR -> {
        path.append(new RoundRectangle2D.Float(3, 5, 26, 24, 7, 7), false);
        path.append(new Line2D.Float(3, 13, 29, 13), false);
        path.append(new Line2D.Float(10, 2, 10, 8), false);
        path.append(new Line2D.Float(22, 2, 22, 8), false);
      }
      case PERSON -> {
        path.append(new Ellipse2D.Float(10, 3, 12, 12), false);
        path.append(new Arc2D.Float(4, 19, 24, 22, 0, 180, Arc2D.OPEN), false);
      }
      case PEOPLE -> {
        path.append(new Ellipse2D.Float(6, 5, 10, 10), false);
        path.append(new Arc2D.Float(1, 19, 20, 19, 0, 180, Arc2D.OPEN), false);
        path.append(new Arc2D.Float(17, 5, 10, 10, -95, 200, Arc2D.OPEN), false);
        path.append(new Arc2D.Float(13, 19, 18, 19, 0, 75, Arc2D.OPEN), false);
      }
      case TAG -> {
        path.moveTo(4, 5);
        path.lineTo(16, 5);
        path.lineTo(28, 17);
        path.lineTo(17, 28);
        path.lineTo(4, 16);
        path.closePath();
        path.append(new Ellipse2D.Float(9, 9.5f, 3, 3), false);
      }
    }
    draw.draw(path);
    draw.dispose();
  }

  /** Reparte el texto en líneas; corta las palabras que no caben y cierra con «…» si sobra texto. */
  static List<String> wrap(Graphics2D g, String value, Font font, int width, int limit) {
    var metrics = g.getFontMetrics(font);
    var lines = new ArrayList<String>();
    var line = new StringBuilder();
    for (String word : value.strip().split("\\s+")) {
      String joined = line.isEmpty() ? word : line + " " + word;
      if (metrics.stringWidth(joined) <= width) {
        line.setLength(0);
        line.append(joined);
        continue;
      }
      if (!line.isEmpty()) lines.add(line.toString());
      line.setLength(0);
      for (int point : word.codePoints().toArray()) {
        if (!line.isEmpty() && metrics.stringWidth(line + Character.toString(point)) > width) {
          lines.add(line.toString());
          line.setLength(0);
        }
        line.appendCodePoint(point);
      }
    }
    if (!line.isEmpty()) lines.add(line.toString());
    if (lines.size() <= limit) return lines;
    var kept = new ArrayList<>(lines.subList(0, limit));
    kept.set(limit - 1, fit(g, kept.get(limit - 1) + " " + lines.get(limit), font, width, true));
    return kept;
  }

  static String fit(Graphics2D g, String value, Font font, int width) {
    return fit(g, value.strip(), font, width, false);
  }

  private static String fit(Graphics2D g, String value, Font font, int width, boolean cut) {
    var metrics = g.getFontMetrics(font);
    if (!cut && metrics.stringWidth(value) <= width) return value;
    int end = value.length();
    while (end > 0 && metrics.stringWidth(value.substring(0, end).stripTrailing() + "…") > width)
      end = value.offsetByCodePoints(end, -1);
    // Prefiere cerrar en una palabra completa.
    int space = value.lastIndexOf(' ', end);
    if (end < value.length() && space > end / 2) end = space;
    return value.substring(0, end).replaceAll("(\\s+\\p{L}{1,3})*[\\s,.;:·-]*$", "") + "…";
  }

  private static byte[] encode(BufferedImage canvas) {
    var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    var out = new ByteArrayOutputStream();
    try (var stream = new MemoryCacheImageOutputStream(out)) {
      var options = writer.getDefaultWriteParam();
      options.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      options.setCompressionQuality(.88f);
      writer.setOutput(stream);
      writer.write(null, new IIOImage(canvas, null, null), options);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } finally {
      writer.dispose();
    }
    return out.toByteArray();
  }

  private static BufferedImage image(byte[] data) {
    if (data == null) return null;
    try {
      return ImageIO.read(new ByteArrayInputStream(data));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  static byte[] resource(String name) {
    try (var in = ShareCard.class.getResourceAsStream("/share/" + name)) {
      if (in == null) throw new IllegalStateException("Missing share resource: " + name);
      return in.readAllBytes();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static Font font(String name) {
    try {
      return Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(resource(name + ".ttf")))
          .deriveFont(Map.of(TextAttribute.KERNING, TextAttribute.KERNING_ON));
    } catch (FontFormatException | IOException failure) {
      throw new IllegalStateException("Invalid share font: " + name, failure);
    }
  }
}
