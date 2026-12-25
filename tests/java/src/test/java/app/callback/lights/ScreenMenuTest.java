package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;
import org.robolectric.annotation.Config;

/** The menu: its words, and the way to each page and back. */
public class ScreenMenuTest extends ScreenCase {
  @Test public void withoutTheHelper() {
    open("");
    golden("menu-no-helper");
  }

  @Test public void withTheHelper() {
    access(true);
    helper(VERSION);
    battery("80", "Charging", "1500000");
    phone.battery("voltage_now", "4200000");
    open("up");
    golden("menu-helper");
  }

  @Test public void eachRowSelected() {
    access(true);
    helper(OLDER);
    open("");
    StringBuilder s = new StringBuilder();
    for (int i = 0; i < 7; i++) {
      s.append(selected()).append('\n');
      press("down");
    }
    ScreenGoldens.check("menu-rows", s.toString());
  }

  @Test public void theBatteryRow() {
    battery("9", "Charging", "-512999"); // no voltage: milliamps
    open("");
    shows("9 %, charging 512 mA");
    battery("100", "Full", "nonsense");
    shows("100 %, using 0 mA");
    battery("55", "Charging", "250000");
    phone.battery("voltage_now", "4000000");
    shows("55 %, charging 1.0 W");
  }

  @Test public void theFrontScreenRow() {
    open("");
    shows("Clock, music, messages. Needs the helper");
    phone.helper("helper", "1.9.9");
    shows("Clock, music, messages. Update the helper");
    front("view=on");
    shows("Front screen / On /");
    front("view=off");
    shows("Front screen / Off /");
    front("view=on");
    phone.helper("front", "failed 7");
    shows("Front screen / Off /");
    phone.helper("front", "failed 6");
    shows("Front screen / On /"); // about an earlier choice
    phone.helper("front", "old 7");
    shows("Front screen / Update Sailfish OS first /");
    front("view=off");
    phone.helper("front", "old 7");
    shows("Front screen / Off /");
  }

  @Test public void theUpdatesRow() {
    helper(VERSION);
    open("");
    shows("Updates / Off. GitHub is not asked /");
    updates().edit().putBoolean("on", true).apply();
    shows("Updates / On /");
    updates().edit().putBoolean("failed", true).apply();
    shows("Updates / Could not check /");
    updates().edit().putString("latest", VERSION).putBoolean("failed", false).apply();
    shows("Updates / Up to date /");
    updates().edit().putString("latest", NEWER).apply();
    shows("Updates / Lights 2.6.0 is out /");
    updates().edit().putBoolean("on", false).apply();
    shows("Updates / Off. GitHub is not asked /");
  }

  /** A failed check after a good one is not mentioned. */
  @Test public void aLaterFailureStaysHidden() {
    updates().edit().putBoolean("on", true).putString("latest", VERSION).putBoolean("failed", true)
      .putLong("checked", System.currentTimeMillis()).apply();
    open("");
    shows("Updates / Up to date /");
  }

  @Test public void noticesTheHelperAndLiveNumbers() {
    open("");
    shows("Calls, SMS, charging. Not installed");
    assertEquals(1000, redrawnAfter());
    helper(VERSION);
    shows("Helper / Installed /");
    assertEquals(2000, redrawnAfter());
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    installSome();
    table(() -> {
      access(true);
      helper(VERSION);
      open("");
    }).everyKey()
      .keys("down ok", "down down ok", "down down down ok", "up up ok", "up ok", "ok back", "down ok back",
        "down down ok back", "down down down ok back", "up up ok back", "up ok back")
      .taps(5, 45, 5, 47, 315, 101, 5, 103, 160, 170, 160, 226, 160, 280, 160, 327, 160, 381, 100, 390, 159, 420,
        161, 420)
      .golden("menu-keys");
  }
}
