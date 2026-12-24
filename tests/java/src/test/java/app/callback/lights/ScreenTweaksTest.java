package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

/** Tweaks: four settings that the helper carries out, and what it says about each. */
public class ScreenTweaksTest extends ScreenCase {
  private static final String TWEAKS = "down down ok";

  /** A helper that can dim the keys, with nothing chosen yet. */
  private void dims() {
    helper(VERSION);
    phone.helper("keypad-light", "");
    phone.helper("keypad-switch", "on");
  }

  private void start() {
    dims();
    open(TWEAKS);
  }

  @Test public void withoutTheHelper() {
    open(TWEAKS);
    golden("tweaks-no-helper");
  }

  @Test public void keypadLight() {
    start();
    golden("tweaks-keypad-full");
    TestPhone.write(phone.file("keypad-light"), "off 1");
    phone.helper("keypad-light", "off 1");
    phone.helper("keypad-switch", "off");
    golden("tweaks-keypad-off");
    phone.helper("keypad-light", "no off 1");
    golden("tweaks-keypad-cannot-dim");
  }

  @Test public void keypadLightNeedsANewerHelper() {
    helper(OLDER);
    open(TWEAKS);
    golden("tweaks-keypad-old-helper");
    press("right");
    press("left");
    press("ok");
    assertFalse(phone.file("keypad-light").exists());
  }

  @Test public void keypadLightLevels() {
    start();
    StringBuilder s = new StringBuilder();
    for (String key : new String[]{"right", "right", "right", "ok", "right", "right", "right", "right", "left",
      "left", "left"}) {
      press(key);
      String[] file = content(phone.file("keypad-light")).split(" ");
      phone.helper("keypad-light", read("keypad-light").trim()); // done at once, with the phone's own switch
      phone.helper("keypad-switch", file[0].equals("off") ? "off" : "on");
      s.append(key).append(": ").append(selected()).append(", file ").append(String.join(" ", file));
    }
    ScreenGoldens.check("tweaks-keypad-levels", s.toString());
  }

  private String read(String file) {
    try {
      return new String(java.nio.file.Files.readAllBytes(phone.file(file).toPath()));
    } catch (java.io.IOException e) {
      throw new AssertionError(e);
    }
  }

  /** The switch in the phone's settings wins, except over a choice the helper has not carried out yet. */
  @Test public void keypadLightFollowsThePhone() {
    start();
    TestPhone.write(phone.file("keypad-light"), "10 5");
    phone.helper("keypad-light", "10 5");
    assertEquals("Keypad light, 10 %", selected());
    phone.helper("keypad-switch", "off");
    assertEquals("Keypad light, Off", selected());
    shows("The keys stay dark.");
    TestPhone.write(phone.file("keypad-light"), "25 6");
    assertEquals("Keypad light, 25 %", selected());
    phone.helper("keypad-light", "25 6");
    phone.helper("keypad-switch", "on");
    assertEquals("Keypad light, 25 %", selected());
    TestPhone.write(phone.file("keypad-light"), "off 7");
    assertEquals("Keypad light, Off", selected());
    phone.helper("keypad-light", "off 7"); // off here but on in the phone's settings: it was turned on there
    assertEquals("Keypad light, Full", selected());
    TestPhone.write(phone.file("keypad-light"), "strange 8");
    phone.helper("keypad-light", "strange 8");
    assertEquals("Keypad light, Full", selected());
  }

  @Test public void sound() {
    start();
    press("down");
    golden("tweaks-sound");
    String[][] routes = {{"bluetooth-sco", "Bluetooth"}, {"speaker", "Speaker"}, {"headset", "Headphones"},
      {"earpiece", "Earpiece"}, {"hdmi", "hdmi"}};
    for (String[] r : routes) {
      phone.helper("route", r[0]);
      shows("Sound goes to: " + r[1] + " /");
    }
    press("left"); // Bluetooth
    phone.helper("sound", "bluetooth");
    phone.helper("bluetooth", "yes");
    shows("Stuck on the speaker, or on a");
    phone.helper("bluetooth", "no");
    golden("tweaks-sound-no-bluetooth");
  }

  @Test public void wifiAndBlueLight() {
    start();
    press("down down");
    golden("tweaks-wifi");
    press("down");
    golden("tweaks-blue");
  }

  /** The arc turns while the helper has not done what was chosen: after a moment, and then for at least one. */
  @Test public void theArcWaitsForTheHelper() {
    String[][] rows = {{"", "keypad-light"}, {"down", "sound"}, {"down down", "wifi"}, {"down down down", "blue"}};
    for (String[] row : rows) {
      forget();
      start();
      press(row[0]);
      if (row[1].equals("blue")) {
        press("ok");
        phone.helper("blue", "off");
      } else press("ok");
      assertFalse(row[1], draw().contains("\narc "));
      after(350);
      assertFalse(row[1], draw().contains("\narc "));
      after(60);
      assertTrue(row[1], draw().contains("\narc "));
      String file = row[1].equals("wifi") ? "wifi-ipv6" : row[1].equals("blue") ? "blue-light" : row[1];
      phone.helper(row[1], read(file).trim());
      after(550);
      assertTrue(row[1], draw().contains("\narc "));
      after(60);
      assertFalse(row[1], draw().contains("\narc "));
    }
  }

  /** On a row that is not live, the page is drawn again while the helper is not done, or the arc would not come. */
  @Test public void looksForTheHelper() {
    start();
    press("down down ok");
    after(500);
    draw();
    assertTrue(draw().contains("\narc "));
    phone.helper("wifi", "off");
    after(700);
    draw();
    after(2000);
    draw();
    redrawn();
    after(1000);
    assertFalse(redrawn());
    press("ok");
    redrawn();
    after(50);
    assertFalse(redrawn());
    after(60);
    assertTrue(redrawn());
  }

  @Test public void theArcTurns() {
    start();
    press("down ok");
    after(500);
    golden("tweaks-waiting");
    String first = arc();
    after(275);
    String then = arc();
    assertEquals(90, (Float.parseFloat(then) - Float.parseFloat(first) + 360) % 360, .1);
    assertEquals(16, redrawnAfter());
  }

  private String arc() {
    var m = java.util.regex.Pattern.compile("(?m)^arc \\S+ from=(\\S+) ").matcher(draw());
    assertTrue(m.find());
    return m.group(1);
  }

  /** The rows about keys and sound follow the phone. */
  @Test public void redraws() {
    start();
    assertEquals(1000, redrawnAfter());
    press("down");
    assertEquals(1000, redrawnAfter());
    press("down");
    assertEquals(-1, redrawnAfter());
    press("down");
    assertEquals(-1, redrawnAfter());
  }

  @Test public void whenItCannotBeSaved() {
    String[] files = {"keypad-light", "sound", "wifi-ipv6", "blue-light"};
    for (int i = 0; i < files.length; i++) {
      forget();
      start();
      assertTrue(phone.file(files[i]).mkdir());
      for (int k = 0; k < i; k++) press("down");
      press("right");
      assertEquals(files[i], "Could not save", ShadowToast.getTextOfLatestToast());
    }
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    table(this::start).everyKey()
      .keys("down left", "down right", "down ok", "down ok ok", "down ok ok ok", "down down left",
        "down down right", "down down ok", "down down ok ok", "up left", "up right", "up ok", "up ok ok", "up up",
        "down down down down", "menu", "down menu")
      .taps(150, 47, 199, 89, 201, 47, 319, 89, 100, 60, 150, 92, 250, 92, 150, 136, 250, 136, 150, 180, 250, 180,
        250, 221, 250, 223, 150, 420, 170, 420)
      .golden("tweaks-keys");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchWithoutTheHelper() {
    table(() -> open(TWEAKS)).everyKey().keys("ok back", "ok menu")
      .taps(160, 45, 160, 47, 160, 381, 100, 384, 170, 420).golden("tweaks-keys-no-helper");
  }
}
