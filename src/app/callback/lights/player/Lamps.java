package app.callback.lights.player;

import android.util.Log;
import app.callback.lights.rules.Rule;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * The five lights, through the file of their driver. Writes only what changes.
 * Except for {@link #isReachable}, only for the thread of the {@link Player}.
 */
final class Lamps {
  static final File DRIVER = new File("/sys/class/leds/aw91xxx_led/dim");
  private static final int UNKNOWN = -1;

  private final File file;
  /** What each light was last set to. */
  final int[] brightness = new int[Rule.LAMP_COUNT];

  Lamps(File file) {
    this.file = file;
    Arrays.fill(brightness, UNKNOWN);
  }

  /** Sets one light, from 0 to 255. If that fails the next call tries again, even with the same value. */
  void set(int lamp, int value) {
    if (brightness[lamp] == value) return;
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(String.format("0x%02x 0x%02x\n", lamp, value).getBytes());
      brightness[lamp] = value;
    } catch (IOException e) {
      Log.e("Lights", "write failed: " + e);
      brightness[lamp] = UNKNOWN;
    }
  }

  boolean isReachable() { return file.canWrite(); }
}
