package app.callback.lights;

import android.graphics.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.robolectric.util.ReflectionHelpers;

/**
 * Writes down each drawing call, one per line, and also draws it into a bitmap.
 * Coordinates are those of the call; scale and translate have lines of their own. A box gives the same line
 * whether it comes as a RectF or as four numbers.
 * A drawing call it does not know fails the test, so that nothing is missing from the record.
 */
public class RecordingCanvas extends Canvas {
  private final List<String> lines = new ArrayList<>();
  private final Bitmap bitmap;
  private String cue;
  private Runnable onCue;

  public RecordingCanvas(int width, int height) {
    this(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888));
  }

  private RecordingCanvas(Bitmap b) {
    super(b);
    bitmap = b;
  }

  /** Runs this once, right after the first text with these words in it is drawn. */
  void onText(String words, Runnable action) {
    cue = words;
    onCue = action;
  }

  /** The calls so far. */
  public String text() { return String.join("\n", lines) + "\n"; }

  /** The picture so far. */
  public Bitmap bitmap() { return bitmap; }

  private void add(String what, Object... parts) {
    StringBuilder s = new StringBuilder(what);
    for (Object p : parts) s.append(' ').append(p instanceof Float ? number((Float) p) : p);
    lines.add(s.toString());
  }

  /** At most two decimals, and none for whole numbers. */
  private static String number(float f) {
    String s = String.format(Locale.US, "%.2f", f).replaceFirst("\\.?0+$", "");
    return s.equals("-0") ? "0" : s;
  }

  private static String color(int c) { return String.format("#%08x", c); }

  private static String box(RectF r) {
    return number(r.left) + "," + number(r.top) + "," + number(r.right) + "," + number(r.bottom);
  }

  private static String box(Rect r) { return r == null ? "all" : box(new RectF(r)); }

  /** Colour with alpha, then only what differs from a plain fill. */
  private static String paint(Paint p) {
    StringBuilder s = new StringBuilder(color(p.getColor()));
    if (p.getStyle() != Paint.Style.FILL) {
      s.append(' ').append(p.getStyle().name().toLowerCase(Locale.ROOT)).append('=')
        .append(number(p.getStrokeWidth()));
      if (p.getStrokeCap() != Paint.Cap.BUTT)
        s.append(" cap=").append(p.getStrokeCap().name().toLowerCase(Locale.ROOT));
    }
    if (p.getShader() != null) s.append(" shader=").append(p.getShader().getClass().getSimpleName());
    if (p.getColorFilter() != null) s.append(" filter=").append(filter(p.getColorFilter()));
    return s.toString();
  }

  private static String filter(ColorFilter f) {
    if (!(f instanceof PorterDuffColorFilter)) return f.getClass().getSimpleName();
    int color = ReflectionHelpers.callInstanceMethod(f, "getColor");
    Object mode = ReflectionHelpers.callInstanceMethod(f, "getMode");
    return mode + color(color);
  }

  /** Size and a hash of the pixels, to tell pictures apart. */
  private static String picture(Bitmap b) {
    int[] pixels = new int[b.getWidth() * b.getHeight()];
    b.getPixels(pixels, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
    return b.getWidth() + "x" + b.getHeight() + String.format("/%08x", Arrays.hashCode(pixels));
  }

  // ---- state ----

  @Override public int save() {
    add("save");
    return super.save();
  }

  @Override public void restore() {
    add("restore");
    super.restore();
  }

  @Override public void scale(float x, float y) {
    add("scale", x, y);
    super.scale(x, y);
  }

  @Override public void translate(float x, float y) {
    add("translate", x, y);
    super.translate(x, y);
  }

  @Override public boolean clipRect(float l, float t, float r, float b) {
    add("clip", box(new RectF(l, t, r, b)));
    return super.clipRect(l, t, r, b);
  }

  // ---- drawing ----

  @Override public void drawColor(int color) {
    add("fill", color(color));
    super.drawColor(color);
  }

  @Override public void drawText(String s, float x, float y, Paint p) {
    add("text", "\"" + s + "\"", x, y, "size=" + number(p.getTextSize()),
      p.getTextAlign().name().toLowerCase(Locale.ROOT), paint(p));
    super.drawText(s, x, y, p);
    if (onCue == null || !s.contains(cue)) return;
    Runnable action = onCue;
    onCue = null;
    action.run();
  }

  @Override public void drawCircle(float x, float y, float radius, Paint p) {
    add("circle", x, y, "r=" + number(radius), paint(p));
    super.drawCircle(x, y, radius, p);
  }

  @Override public void drawLine(float x1, float y1, float x2, float y2, Paint p) {
    add("line", x1, y1, x2, y2, paint(p));
    super.drawLine(x1, y1, x2, y2, p);
  }

  @Override public void drawRect(float l, float t, float r, float b, Paint p) {
    add("rect", box(new RectF(l, t, r, b)), paint(p));
    super.drawRect(l, t, r, b, p);
  }

  @Override public void drawRect(RectF r, Paint p) { drawRect(r.left, r.top, r.right, r.bottom, p); }

  @Override public void drawOval(float l, float t, float r, float b, Paint p) {
    add("oval", box(new RectF(l, t, r, b)), paint(p));
    super.drawOval(l, t, r, b, p);
  }

  @Override public void drawOval(RectF r, Paint p) { drawOval(r.left, r.top, r.right, r.bottom, p); }

  @Override public void drawArc(float l, float t, float r, float b, float from, float sweep, boolean center,
    Paint p) {
    add("arc", box(new RectF(l, t, r, b)), "from=" + number(from), "sweep=" + number(sweep),
      center ? "wedge" : "open", paint(p));
    super.drawArc(l, t, r, b, from, sweep, center, p);
  }

  @Override public void drawArc(RectF r, float from, float sweep, boolean center, Paint p) {
    drawArc(r.left, r.top, r.right, r.bottom, from, sweep, center, p);
  }

  @Override public void drawBitmap(Bitmap b, Rect from, RectF to, Paint p) {
    add("bitmap", picture(b), "from=" + box(from), "to=" + box(to), paint(p),
      p.isFilterBitmap() ? "smooth" : "sharp");
    super.drawBitmap(b, from, to, p);
  }

  // ---- not used by the app ----

  private static AssertionError unknown(String call) {
    return new AssertionError("RecordingCanvas does not record " + call + ": add it");
  }

  @Override public void drawPath(Path path, Paint p) { throw unknown("drawPath"); }
  @Override public void drawPaint(Paint p) { throw unknown("drawPaint"); }
  @Override public void drawPoint(float x, float y, Paint p) { throw unknown("drawPoint"); }
  @Override public void drawRect(Rect r, Paint p) { throw unknown("drawRect(Rect)"); }
  @Override public void drawRoundRect(RectF r, float rx, float ry, Paint p) { throw unknown("drawRoundRect"); }

  @Override public void drawRoundRect(float l, float t, float r, float b, float rx, float ry, Paint p) {
    throw unknown("drawRoundRect");
  }

  @Override public void drawLines(float[] points, Paint p) { throw unknown("drawLines"); }

  @Override public void drawText(CharSequence s, int start, int end, float x, float y, Paint p) {
    throw unknown("drawText(CharSequence)");
  }

  @Override public void drawText(String s, int start, int end, float x, float y, Paint p) {
    throw unknown("drawText(part)");
  }

  @Override public void drawText(char[] s, int at, int count, float x, float y, Paint p) {
    throw unknown("drawText(char[])");
  }

  @Override public void drawBitmap(Bitmap b, float x, float y, Paint p) { throw unknown("drawBitmap(x, y)"); }
  @Override public void drawBitmap(Bitmap b, Rect from, Rect to, Paint p) { throw unknown("drawBitmap(Rect)"); }
  @Override public void drawBitmap(Bitmap b, Matrix m, Paint p) { throw unknown("drawBitmap(Matrix)"); }
  @Override public void rotate(float degrees) { throw unknown("rotate"); }
  @Override public void concat(Matrix m) { throw unknown("concat"); }
  @Override public boolean clipRect(RectF r) { throw unknown("clipRect(RectF)"); }
  @Override public boolean clipPath(Path p) { throw unknown("clipPath"); }
}
