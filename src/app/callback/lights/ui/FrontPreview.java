package app.callback.lights.ui;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The front screen in small, pixel for pixel. Its pictures are made by dev/front-preview.js with the front
 * screen's own drawing code; only the name of the city is put together here, from a picture of the letters.
 */
final class FrontPreview {
  /** Where words next to a preview start, and how wide they can be. */
  static final float TEXT_X = 118;
  static final float TEXT_WIDTH = 198;

  // In pixels of the phone's own screen.
  private static final int WIDTH = 128;
  private static final int HEIGHT = 160;
  private static final int CITY_Y = 124;
  /** A dot of the front screen is this wide and high. */
  private static final int DOT = 2;

  // The letters in letters.png and how many dots wide each is, as dev/front-preview.js prints them.
  private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZČĆŠŽĐ0123456789-.' ";
  private static final String WIDTHS = "444444443444554444454555554445543444444443112";
  private static final String LETTERS_PICTURE = "letters";
  // In dots.
  private static final int LETTER_CELL_WIDTH = 6;
  private static final int LETTER_WIDTH = 5;
  private static final int LETTER_HEIGHT = 8;
  private static final int LINE_WIDTH = 64;

  private static final int SCREEN_COLOR = 0xff000000;
  private static final int CITY_COLOR = 0xff5ab9ff;

  private final AssetManager assets;
  /** By name; null for one that could not be read. */
  private final Map<String, Bitmap> pictures = new HashMap<>();

  FrontPreview(AssetManager assets) { this.assets = assets; }

  /** See {@link Painter#frontPreview}. pixel is the size of one pixel of the phone's screen in dp. */
  void draw(Canvas canvas, Paint paint, float x, float y, float pixel, String name, String city, boolean lit) {
    RectF screen = new RectF(x, y, x + WIDTH * pixel, y + HEIGHT * pixel);
    paint.setColor(Palette.UNLIT);
    canvas.drawRect(x - pixel, y - pixel, screen.right + pixel, screen.bottom + pixel, paint);
    paint.setColor(SCREEN_COLOR);
    canvas.drawRect(screen, paint);
    Bitmap picture = name == null ? null : picture(name);
    if (picture == null) return;
    paint.setFilterBitmap(false);
    paint.setAlpha(lit ? Palette.OPAQUE : Palette.FAINT);
    canvas.drawBitmap(picture, null, screen, paint);
    if (!city.isEmpty()) {
      drawCity(canvas, paint, shortened(inOurLetters(city)), x, y + CITY_Y * pixel, DOT * pixel);
    }
    paint.setAlpha(Palette.OPAQUE);
  }

  private Bitmap picture(String name) {
    if (!pictures.containsKey(name)) pictures.put(name, load(name));
    return pictures.get(name);
  }

  private Bitmap load(String name) {
    try (InputStream in = assets.open("front/" + name + ".png")) {
      return BitmapFactory.decodeStream(in);
    } catch (IOException e) {
      return null;
    }
  }

  // ---- the city, below the sky ----

  /** Writes a name in the middle of the line that starts at x. dot is the size of a dot in dp. */
  private void drawCity(Canvas canvas, Paint paint, String name, float x, float y, float dot) {
    Bitmap letters = picture(LETTERS_PICTURE);
    if (letters == null) return;
    paint.setColorFilter(new PorterDuffColorFilter(CITY_COLOR, PorterDuff.Mode.SRC_IN));
    int position = (LINE_WIDTH - width(name)) / 2;
    for (char letter : name.toCharArray()) {
      int cell = LETTERS.indexOf(letter) * LETTER_CELL_WIDTH;
      Rect from = new Rect(cell, 0, cell + LETTER_WIDTH, LETTER_HEIGHT);
      float left = x + position * dot;
      float right = x + (position + LETTER_WIDTH) * dot;
      canvas.drawBitmap(letters, from, new RectF(left, y, right, y + LETTER_HEIGHT * dot), paint);
      position += width(letter) + 1;
    }
    paint.setColorFilter(null);
  }

  /** The name with only letters there is a picture of: others lose their accent, or are left out. */
  private static String inOurLetters(String name) {
    String upper = name.toUpperCase(Locale.ROOT)
      .replace('Ł', 'L')
      .replace('Ø', 'O')
      .replace("Æ", "AE")
      .replace("Œ", "OE");
    StringBuilder result = new StringBuilder();
    for (char letter : upper.toCharArray()) {
      char known = isKnown(letter) ? letter : withoutAccent(letter);
      if (isKnown(known)) result.append(known);
    }
    return result.toString();
  }

  private static boolean isKnown(char letter) { return LETTERS.indexOf(letter) >= 0; }

  private static char withoutAccent(char letter) {
    return Normalizer.normalize(String.valueOf(letter), Normalizer.Form.NFD).charAt(0);
  }

  /** Leaves out words at the end, then letters, until it fits on the line. */
  private static String shortened(String name) {
    String result = name;
    while (width(result) > LINE_WIDTH) {
      int lastSpace = result.lastIndexOf(' ');
      result = result.substring(0, lastSpace > 0 ? lastSpace : result.length() - 1);
    }
    return result;
  }

  /** In dots, with one between two letters. */
  private static int width(String name) {
    int width = -1;
    for (char letter : name.toCharArray()) width += width(letter) + 1;
    return width;
  }

  private static int width(char letter) { return WIDTHS.charAt(LETTERS.indexOf(letter)) - '0'; }
}
