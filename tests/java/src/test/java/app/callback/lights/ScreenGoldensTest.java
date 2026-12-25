package app.callback.lights;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.file.Files;
import org.junit.Test;

/** The golden files themselves. */
public class ScreenGoldensTest {
  @Test public void aMissingFileFails() {
    org.junit.Assume.assumeFalse(Boolean.getBoolean("goldens.write"));
    AssertionError e = assertThrows(AssertionError.class, () -> ScreenGoldens.check("no-such-page", "text\n"));
    assertTrue(e.getMessage(), e.getMessage().startsWith("No golden file"));
    assertFalse(new File(ScreenGoldens.folder(), "no-such-page.txt").exists());
  }

  /** Files that no test names any more. Numbered and joined names count by their first part. */
  @Test public void noneIsLeftOver() throws Exception {
    StringBuilder tests = new StringBuilder();
    for (File f : new File("src/test/java/app/callback/lights").listFiles((d, n) -> n.startsWith("Screen")))
      tests.append(new String(Files.readAllBytes(f.toPath())));
    for (String name : ScreenGoldens.folder().list()) {
      name = name.replace(".txt", "");
      assertTrue(name, tests.indexOf("\"" + name + "\"") >= 0
        || tests.indexOf("\"" + name.substring(0, name.lastIndexOf('-') + 1) + "\"") >= 0);
    }
  }
}
