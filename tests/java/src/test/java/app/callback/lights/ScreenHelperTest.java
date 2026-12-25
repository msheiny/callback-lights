package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;
import org.robolectric.annotation.Config;

/** The Helper page: how to install it, or what it does. */
public class ScreenHelperTest extends ScreenCase {
  private static final String HELPER = "up up ok";

  @Test public void missing() {
    open(HELPER);
    golden("helper-missing");
    assertEquals(1000, redrawnAfter());
    press("ok");
    golden("helper-downloaded");
    assertEquals(1000, redrawnAfter());
    press("back ok");
    shows("The white page stays empty."); // until Lights is closed
  }

  @Test public void installed() {
    helper(VERSION);
    open(HELPER);
    golden("helper-installed");
    assertEquals(-1, redrawnAfter());
  }

  @Test public void outdated() {
    helper(OLDER);
    TestPhone.write(phone.file("blue-light"), "on");
    phone.helper("blue", "on");
    open(HELPER);
    golden("helper-outdated");
    assertEquals(1000, redrawnAfter());
  }

  /** Helpers before 1.9.3 said only "1". */
  @Test public void veryOld() {
    helper("1");
    open(HELPER);
    shows("The helper is installed.");
    assertEquals("Update", rightKey());
  }

  @Test public void versionsAreComparedByNumber() {
    String[][] cases = {{"2.5", ""}, {"2.5.0.1", ""}, {"2.10.0", ""}, {"3", ""}, {"2.4.99", "Update"},
      {"2", "Update"}, {"2.x", "Update"}};
    for (String[] c : cases) {
      forget();
      helper(c[0]);
      open(HELPER);
      assertEquals(c[0], c[1], rightKey());
    }
  }

  @Test public void comesBackToWhereItWasOpened() {
    access(true);
    String[][] ways = {{HELPER, "Lights"}, {"ok ok", "Front screen"}, {"down ok ok", "Notifications"},
      {"down down ok ok", "Tweaks"}, {"down down down ok ok", "Battery"}};
    for (String[] w : ways) {
      forget();
      open(w[0]);
      assertEquals("Helper", title());
      press("back");
      assertEquals(w[0], w[1], title());
    }
  }

  /** Installed while the page of the missing one was open, from the list of apps. */
  @Test public void installedMeanwhile() {
    access(true);
    open("down ok ok");
    helper(VERSION);
    shows("The helper 2.5.0 is installed.");
    press("back");
    assertEquals("Notifications [Back|Quiet hours] Calls, Chase, while ringing", where());
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    installSome();
    table(() -> {
      access(true);
      open(HELPER);
    }).everyKey().taps(160, 45, 160, 47, 160, 381, 100, 384, 170, 384).golden("helper-keys-missing");
    table(() -> {
      access(true);
      helper(OLDER);
      open(HELPER);
    }).everyKey().taps(160, 200, 100, 420, 170, 420).golden("helper-keys-outdated");
    table(() -> {
      access(true);
      helper(VERSION);
      open(HELPER);
    }).everyKey().taps(160, 45, 160, 200, 100, 420, 170, 420).golden("helper-keys-installed");
  }
}
