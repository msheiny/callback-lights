package app.callback.lights;

import static org.junit.Assert.*;

import android.view.View;
import android.view.ViewGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Lights starts and draws its menu, with the real manifest, font and pictures. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class SmokeTest {
  // In full, as the app has a class Rule of its own.
  @org.junit.Rule public final TestPhone phone = new TestPhone();

  @Test public void drawsTheMenu() throws Exception {
    phone.battery("capacity", "71");
    phone.battery("status", "Discharging");
    phone.battery("current_now", "-123000");
    Main main = Robolectric.buildActivity(Main.class).setup().get();
    View page = ((ViewGroup) main.findViewById(android.R.id.content)).getChildAt(0);
    RecordingCanvas c = new RecordingCanvas(page.getWidth(), page.getHeight());
    page.draw(c);

    String version = main.getPackageManager().getPackageInfo("app.callback.lights", 0).versionName;
    assertTrue(version, version.matches("\\d+(\\.\\d+)+"));
    assertEquals("480x640", page.getWidth() + "x" + page.getHeight());
    assertTrue(c.text(), c.text().contains("text \"71 %, using 123 mA\" 36 258 size=15 left #ffbababa\n"));
    assertTrue(c.text(), c.text().contains("text \"Version " + version + "\" 304 370 size=15 right #ffbababa\n"));
  }
}
