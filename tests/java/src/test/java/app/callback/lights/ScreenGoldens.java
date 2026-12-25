package app.callback.lights;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Compares what a test got with the text committed in src/test/resources/screens. A missing file is a failure.
 * To write the files anew, after a change that is meant to be seen:
 *   gradle -p tests/java test --tests '*Screen*' -Dgoldens.write=true
 * Then read the diff. That run, and each failure, also leaves the picture and the text in build/screens.
 */
final class ScreenGoldens {
  private static final File COMMITTED = new File("src/test/resources/screens"),
    RESULTS = new File("build/screens");
  private static final boolean WRITE = Boolean.getBoolean("goldens.write");

  private ScreenGoldens() {}

  static File folder() { return COMMITTED; }

  static void check(String name, String text) { check(name, text, null); }

  /** picture: the same page as pixels, only to look at; null if there is none. */
  static void check(String name, String text, Bitmap picture) {
    File golden = new File(COMMITTED, name + ".txt");
    try {
      if (WRITE) {
        write(golden, text);
        keep(name, text, picture);
        return;
      }
      String wanted = golden.exists() ? new String(Files.readAllBytes(golden.toPath()), StandardCharsets.UTF_8)
        : null;
      if (text.equals(wanted)) return;
      keep(name, text, picture);
      assertNotNull("No golden file " + golden + "; ScreenGoldens says how to write it", wanted);
      assertEquals(name, wanted, text);
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  private static void keep(String name, String text, Bitmap picture) throws IOException {
    write(new File(RESULTS, name + ".txt"), text);
    if (picture == null) return;
    try (FileOutputStream out = new FileOutputStream(new File(RESULTS, name + ".png"))) {
      picture.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
  }

  private static void write(File f, String text) throws IOException {
    f.getParentFile().mkdirs();
    Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
  }
}
