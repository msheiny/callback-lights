package app.callback.lights.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws the pieces that pages are made of, and remembers where a finger can tap. A page is 320 dp wide on any
 * screen; every position and size is in dp, and the y of a text is that of its baseline.
 */
public final class Painter {
  public static final float WIDTH = 320;
  public static final float LEFT = 16;
  public static final float RIGHT = 304;

  public static final float ROW_HEIGHT = 56;
  /** Where the words of a row start, after the dot of the selected one. */
  public static final float ROW_INDENT = 36;
  private static final float ROW_TEXT_WIDTH = 270;
  private static final float ROW_NAME_SIZE = 22;
  public static final float ROW_DETAIL_SIZE = 15;
  /** From the top of a row to the baseline of its detail. */
  public static final float ROW_DETAIL_BASELINE = 44;

  /** From the middle of an option to the baseline of its words. */
  private static final float OPTION_BASELINE = 7;
  public static final float OPTION_LABEL_SIZE = 20;
  public static final float OPTION_ARROW_LEFT = 170;
  public static final float OPTION_ARROW_RIGHT = 298;
  private static final float OPTION_VALUE_X = 234;

  public static final float NOTE_SIZE = 17;
  private static final float NOTE_WIDTH = 290;
  private static final float NOTE_LINE_HEIGHT = 23;

  private static final long SPINNER_TURN_MILLIS = 1100;

  /** An action and the part of the page that starts it. */
  private static final class TapArea {
    final RectF area;
    final Runnable action;

    TapArea(RectF area, Runnable action) {
      this.area = area;
      this.action = action;
    }
  }

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  /** A glow with radius 1 around the origin, stretched over the selected row. */
  private final Shader glow = new RadialGradient(0, 0, 1,
    new int[]{0x943aa9b1, 0x4d3aa9b1, 0x003aa9b1}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
  private final FrontPreview preview;
  private final List<TapArea> tapAreas = new ArrayList<>();

  private Canvas canvas;
  private float height;
  private float pixel;

  Painter(Context context) {
    paint.setTypeface(Typeface.createFromAsset(context.getAssets(), "SourceSans3-Regular.ttf"));
    preview = new FrontPreview(context.getAssets());
  }

  /** Starts a new drawing on a canvas that is scaled to dp. pixel is the size of one pixel of the screen. */
  void begin(Canvas canvas, float height, float pixel) {
    this.canvas = canvas;
    this.height = height;
    this.pixel = pixel;
    tapAreas.clear();
  }

  /** The height of the page. */
  public float height() { return height; }

  // ---- taps ----

  /** Runs this when the area is tapped. Where areas overlap the first one counts. */
  public void onTap(float left, float top, float right, float bottom, Runnable action) {
    tapAreas.add(new TapArea(new RectF(left, top, right, bottom), action));
  }

  void tap(float x, float y) {
    for (TapArea tapArea : tapAreas) {
      if (!tapArea.area.contains(x, y)) continue;
      tapArea.action.run();
      return;
    }
  }

  // ---- text: cut off with "…" where it would be wider than maxWidth ----

  public void textLeft(String text, float x, float y, float size, int color, float maxWidth) {
    text(text, x, y, size, color, Paint.Align.LEFT, maxWidth);
  }

  public void textRight(String text, float x, float y, float size, int color, float maxWidth) {
    text(text, x, y, size, color, Paint.Align.RIGHT, maxWidth);
  }

  public void textCentered(String text, float x, float y, float size, int color, float maxWidth) {
    text(text, x, y, size, color, Paint.Align.CENTER, maxWidth);
  }

  private void text(String text, float x, float y, float size, int color, Paint.Align align, float maxWidth) {
    paint.setTextSize(size);
    paint.setColor(color);
    paint.setTextAlign(align);
    String shown = text;
    if (paint.measureText(text) > maxWidth) {
      int fitting = paint.breakText(text, true, maxWidth - paint.measureText("…"), null);
      shown = text.substring(0, fitting).trim() + "…";
    }
    canvas.drawText(shown, x, y, paint);
  }

  /** Lines of explanation, the first with its baseline at y. */
  public void note(float y, String... lines) {
    for (int i = 0; i < lines.length; i++) {
      textLeft(lines[i], LEFT, y + i * NOTE_LINE_HEIGHT, NOTE_SIZE, Palette.GREY, NOTE_WIDTH);
    }
  }

  /** One line of a table: the label on the left, the value on the right. */
  public void tableLine(float y, String label, String value) {
    textLeft(label, LEFT, y, NOTE_SIZE, Palette.GREY, 160);
    textRight(value, RIGHT, y, NOTE_SIZE, Palette.WHITE, 140);
  }

  // ---- rows ----

  /** A row of a list: a name with a detail under it. */
  public void row(float y, String name, String detail, boolean selected) {
    row(y, ROW_INDENT, name, detail, ROW_TEXT_WIDTH, selected);
  }

  /** The same with its words starting at x and at most maxWidth wide. */
  public void row(float y, float x, String name, String detail, float maxWidth, boolean selected) {
    if (selected) {
      highlight(y, ROW_HEIGHT);
      circle(x - 15, y + ROW_HEIGHT / 2, 5, Palette.WHITE, Palette.OPAQUE);
    }
    textLeft(name, x, y + 25, ROW_NAME_SIZE, Palette.WHITE, maxWidth);
    int detailColor = selected ? Palette.PALE_TEAL : Palette.GREY;
    textLeft(detail, x, y + ROW_DETAIL_BASELINE, ROW_DETAIL_SIZE, detailColor, maxWidth);
  }

  /** A setting with a value between two arrows. */
  public void option(float y, float height, String label, String value, boolean selected) {
    float middle = y + height / 2;
    float baseline = middle + OPTION_BASELINE;
    int arrowColor = selected ? Palette.WHITE : Palette.GREY;
    if (selected) highlight(y, height);
    textLeft(label, LEFT, baseline, OPTION_LABEL_SIZE, Palette.WHITE, 134);
    arrow(OPTION_ARROW_LEFT, middle, -1, arrowColor);
    arrow(OPTION_ARROW_RIGHT, middle, 1, arrowColor);
    int valueColor = selected ? Palette.PALE_TEAL : Palette.GREY;
    textCentered(value, OPTION_VALUE_X, baseline, 19, valueColor, 112);
  }

  /** The baseline for the words of an option that is drawn by hand. */
  public static float optionBaseline(float y, float height) { return y + height / 2 + OPTION_BASELINE; }

  /** The glow behind the selected row. */
  public void highlight(float y, float height) {
    canvas.save();
    canvas.clipRect(0, y, WIDTH, y + height);
    canvas.translate(128, y + height / 2);
    canvas.scale(198, height * .7f);
    paint.setColor(Palette.WHITE);
    paint.setShader(glow);
    canvas.drawCircle(0, 0, 1, paint);
    paint.setShader(null);
    canvas.restore();
  }

  // ---- shapes ----

  /** An arrow head to the left (-1) or right (1), with its middle at x, y. */
  public void arrow(float x, float y, int direction, int color) {
    float point = x + 3 * direction;
    float back = x - 3 * direction;
    line(back, y - 6, point, y, 2, color);
    line(point, y, back, y + 6, 2, color);
  }

  public void circle(float x, float y, float radius, int color, int alpha) {
    paint.setColor(color);
    paint.setAlpha(alpha);
    canvas.drawCircle(x, y, radius, paint);
  }

  public void ring(float x, float y, float radius, float thickness, int color) {
    startLine(thickness, color);
    canvas.drawCircle(x, y, radius, paint);
    paint.setStyle(Paint.Style.FILL);
  }

  public void line(float x1, float y1, float x2, float y2, float thickness, int color) {
    startLine(thickness, color);
    canvas.drawLine(x1, y1, x2, y2, paint);
    paint.setStyle(Paint.Style.FILL);
  }

  private void startLine(float thickness, int color) {
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(thickness);
    paint.setColor(color);
  }

  /** A small arc at the end of the title line, which turns with time: something is being done. */
  void spinner(long time) {
    RectF box = new RectF(288, 16, RIGHT, 32);
    paint.setStrokeCap(Paint.Cap.ROUND);
    startLine(2, Palette.UNLIT);
    canvas.drawOval(box, paint);
    startLine(2, Palette.TEAL);
    canvas.drawArc(box, time % SPINNER_TURN_MILLIS * 360f / SPINNER_TURN_MILLIS, 90, false, paint);
    paint.setStyle(Paint.Style.FILL);
    paint.setStrokeCap(Paint.Cap.BUTT);
  }

  // ---- the front screen in small ----

  /**
   * Draws a page of the front screen at the left, with its top at y.
   *
   * @param picture the name of the page, or null for a dark screen
   * @param city the city to write on the page of the weather, or empty
   * @param lit whether the front screen is on; otherwise the page is faint
   */
  public void frontPreview(float y, String picture, String city, boolean lit) {
    preview.draw(canvas, paint, LEFT, y, pixel, picture, city, lit);
  }

  /** Lines of explanation next to a preview. */
  public void previewNote(float y, String... lines) {
    for (int i = 0; i < lines.length; i++) {
      textLeft(lines[i], FrontPreview.TEXT_X, y + i * 21, 16, Palette.GREY, FrontPreview.TEXT_WIDTH);
    }
  }

  public void previewTitle(float y, String title) {
    textLeft(title, FrontPreview.TEXT_X, y, 18, Palette.WHITE, FrontPreview.TEXT_WIDTH);
  }
}
