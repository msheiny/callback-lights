package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;
import org.robolectric.annotation.Config;

/** The list of apps, adding to it, the lights of one app, and quiet hours. */
public class ScreenNotificationsTest extends ScreenCase {
  private static final String LIST = "down ok";

  private void rule(String key, String value) { lights().edit().putString("r:" + key, value).commit(); }

  private void person(String app, String name) {
    lights().edit().putString("n:" + app + "/" + name, name).commit();
  }

  /** With the helper and all apps, the list open. */
  private void list() {
    access(true);
    helper(VERSION);
    open(LIST);
  }

  /** The page of this row; rows count from the top. */
  private void edit(int row) {
    list();
    for (int i = 0; i < row; i++) press("down");
    press("ok");
  }

  // ---- the list ----

  @Test public void withoutAccess() {
    open(LIST);
    golden("list-no-access");
  }

  @Test public void withoutTheHelper() {
    installSome();
    access(true);
    open(LIST);
    golden("list-no-helper");
  }

  @Test public void withTheHelper() {
    installSome();
    person(CHAT, "Mia");
    rule(CHAT + "/Mia", "31,3,4,2,2,1");
    rule("@sms", "16,1,1,1,1,0");
    rule("@missed", "0,1,1,1,1,1");
    list();
    golden("list-top");
    for (int i = 0; i < 8; i++) press("down");
    golden("list-scrolled");
    press("up up");
    golden("list-scrolled-up"); // the rows stay where they are
    press("up up up up");
    assertEquals("SMS, Off", selected());
  }

  @Test public void nothingInstalled() {
    access(true);
    open(LIST);
    golden("list-empty");
  }

  /**
   * Names that are too long end in three dots: in the list, beside the lights, under an app, and at the top of a
   * page.
   */
  @Test public void longNames() {
    install("org.long", "An app with quite a long name for this list", false, true);
    install("org.other", "Another one with a long name, not in the list", false, false);
    person("org.long", "Someone with a rather long name as well");
    list();
    press("up up up");
    golden("list-long-names");
    press("ok");
    golden("edit-long-name");
    press("back up");
    press("down down down ok");
    golden("add-long-name");
  }

  /** The whole list, row by row: own rules first, then by name, with people under their app. */
  @Test public void theOrder() {
    installSome();
    install("org.zoo", "Zoo", false, true);
    install("org.art", "art", false, true);
    install("org.older", "Older", false, false, 32); // from before apps had to ask
    install("com.android.mail", "System mail", true, false, 30);
    install("com.android.dialer", "Dialer", true, false);
    install("org.said", "Said", false, false);
    rule("org.zoo", "1,0,0,0,0,1");
    lights().edit().putBoolean("s:org.said", true).putBoolean("l:org.art", false)
      .putBoolean("l:com.android.camera", true).putBoolean("l:@low", false).commit();
    person("org.zoo", "Zed");
    person("org.zoo", "anna");
    person("@call", "Mia");
    list();
    StringBuilder s = new StringBuilder();
    String first = selected();
    do {
      s.append(selected()).append('\n');
      press("down");
    } while (!selected().equals(first));
    press("up ok");
    s.append("--\n");
    first = selected();
    do {
      s.append(selected()).append('\n');
      press("down");
    } while (!selected().equals(first));
    ScreenGoldens.check("list-order", s.toString());
  }

  /** Access is looked at again on coming back, not before. */
  @Test public void accessGivenMeanwhile() {
    installSome();
    open(LIST);
    press("ok");
    assertEquals("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", started());
    access(true);
    shows("Press OK and turn on Lights");
    controller.pause().resume();
    assertEquals("Notifications [Back|Quiet hours] Calls, SMS, charging, Install the helper", where());
  }

  // ---- adding ----

  @Test public void add() {
    installSome();
    access(true);
    helper(VERSION);
    lights().edit().putBoolean("l:" + MAIL, false).putBoolean("l:@low", false).commit();
    open(LIST + " up ok");
    golden("add-some");
  }

  @Test public void addNothing() {
    access(true);
    open(LIST + " up ok");
    golden("add-none");
  }

  @Test public void addMany() {
    for (int i = 1; i <= 9; i++) install("org.tool" + i, "Tool " + i, false, false);
    access(true);
    open(LIST + " up ok up");
    golden("add-scrolled");
    press("ok");
    assertEquals("Notifications [Back|Quiet hours] Tool 9, No lights", where());
    assertEquals("true", state().get("lights/l:org.tool9"));
  }

  // ---- one app ----

  @Test public void calls() {
    edit(0);
    golden("edit-calls");
  }

  @Test public void charging() {
    edit(3);
    golden("edit-charging");
  }

  @Test public void eachRowOfAnApp() {
    installSome();
    rule(MAIL, "18,2,0,2,2,0");
    edit(6);
    assertEquals("Mail", title());
    for (int i = 0; i < 8; i++) {
      golden("edit-mail-" + i);
      press("down");
    }
    assertEquals("light Orange", selected()); // round again, on the first light that is on
  }

  @Test public void aPerson() {
    installSome();
    person(CHAT, "Mia");
    edit(7);
    golden("edit-person");
    press("up");
    assertEquals("Remove from list", selected());
  }

  @Test public void theWordsForTime() {
    String[] rows = {"While ringing", "Until read", "Until read", "All the time", "All the time", "10 min"};
    String[] keys = {"@call", "@missed", "@sms", "@charge", "@full", "@low"};
    for (String k : keys) rule(k, "1,0,4,0,0,1");
    for (int i = 0; i < rows.length; i++) {
      edit(i);
      assertEquals(rows[i], texts().replaceFirst(".* / Time / ", "").replaceFirst(" / .*", ""));
      close();
    }
  }

  @Test public void theLedIsNotThere() {
    assertTrue(phone.led().delete());
    edit(0);
    assertEquals("Lights can't be reached", title());
  }

  /** A touched light is selected too, from whatever row. */
  @Test public void touchingALight() {
    edit(0);
    press("down down");
    assertEquals("Mode, Chase", selected());
    tap(160, 80);
    assertEquals("light Yellow", selected());
    assertEquals("27,3,4,2,1,1", state().get("lights/r:@call"));
  }

  /** Every light, and every value of each row, as stored. */
  @Test public void everyValue() {
    installSome();
    edit(6);
    StringBuilder s = new StringBuilder(where()).append('\n');
    for (int i = 0; i < 5; i++) {
      press("ok");
      s.append(selected()).append(' ').append(state().get("lights/r:" + CHAT)).append('\n');
      press("right");
    }
    int[] values = {2, 4, 5, 3, 3};
    for (int row = 0; row < 5; row++) {
      press("down");
      for (int i = 0; i <= values[row]; i++) {
        press("right");
        s.append(selected()).append(' ').append(state().get("lights/r:" + CHAT)).append('\n');
      }
      press("left");
      s.append(selected()).append(' ').append(state().get("lights/r:" + CHAT)).append('\n');
    }
    ScreenGoldens.check("edit-values", s.toString());
  }

  // ---- the test of the lights ----

  /** Tests the lights for calls. The first time all five are written, the second only what changes. */
  private void test() {
    edit(0);
    press("menu menu menu");
  }

  /** The page and the phone show the same: the light that is on, bright or dark. */
  @Test public void testing() {
    rule("@call", "1,1,0,1,2,1"); // red blinks for 5 s
    test();
    golden("edit-testing");
    assertEquals("0x00 0xff\n", led());
    assertEquals("the page follows", 50, nextDraw());
    press("menu menu"); // from the start again
    after(520);
    assertEquals("0x00 0x00\n", led());
    assertTrue(draw().contains("circle 44 76 r=16 #2ec4605a"));
    after(500);
    assertEquals("0x00 0xff\n", led());
    assertTrue(draw().contains("circle 44 76 r=16 #ffc4605a"));
    press("menu");
    assertEquals("0x00 0x00\n", led());
    assertEquals("Test", rightKey());
    press("menu");
    after(4900);
    assertEquals("Stop", rightKey());
    after(200);
    assertEquals("Test", rightKey());
    assertEquals("0x00 0x00\n", led());
  }

  private int nextDraw() {
    after(200);
    draw();
    after(200); // what the keys asked for
    draw();
    after(200);
    draw();
    redrawn();
    for (int i = 1; i < 1000; i++) {
      after(1);
      if (redrawn()) return i;
    }
    return -1;
  }

  @Test public void testingIgnoresOffAndQuietHours() {
    lights().edit().putInt("from", 0).putInt("to", 23).commit();
    rule("@call", "4,0,4,0,0,0");
    test();
    assertEquals("0x02 0x18\n", led());
    after(14_900);
    assertEquals("0x02 0x18\n", led());
    after(200);
    assertEquals("0x02 0x00\n", led()); // until read: 15 s here
  }

  @Test public void nothingToTest() {
    rule("@call", "0,0,0,0,0,1");
    edit(0);
    press("menu");
    assertEquals("Test", rightKey());
    assertEquals("", led());
  }

  /** The player answers from its own thread, so the page is drawn once more a moment after the key. */
  @Test public void drawnAgainAfterTheTestKey() {
    rule("@call", "0,0,0,0,0,1");
    edit(0);
    after(500);
    press("menu");
    after(50);
    draw();
    redrawn();
    after(20);
    assertFalse(redrawn());
    after(30);
    assertTrue(redrawn());
  }

  /** Any change, and leaving in any way, ends it. */
  @Test public void whatEndsATest() {
    installSome();
    rule("@call", "1,0,4,1,2,1");
    for (String keys : new String[]{"menu", "back", "ok", "down right", "up ok", "up up ok"}) {
      test();
      assertEquals("0x00 0xff\n", led());
      press(keys);
      assertEquals(keys, "0x00 0x00\n", led());
      close();
      lights().edit().remove("l:@call").putString("r:@call", "1,0,4,1,2,1").commit();
    }
    test();
    press("down down");
    assertEquals("0x00 0xff\n", led()); // only looking around does not
    press("up up right");
    assertEquals("0x00 0xff\n", led());
    controller.pause();
    idle();
    assertEquals("0x00 0x00\n", led());
  }

  // ---- while the cable is in ----

  /** The steady light for charging follows each change at once. */
  @Test public void chargingFollows() {
    lights().edit().putBoolean("quiet", false).putString("r:@charge", "1,0,4,0,0,1").commit();
    battery("50", "Charging", "0");
    notifications(MAIL);
    assertEquals("0x00 0x18\n", led());
    edit(3);
    press("up up right right"); // Brightness is above Remove
    assertEquals("Brightness, High", selected());
    assertEquals("0x00 0xff\n", led());
    press("down ok");
    assertEquals("0x00 0x00\n", led()); // removed
    press("up");
    for (int i = 0; i < 12 && !selected().startsWith("Add to list"); i++) press("down");
    press("ok ok"); // back in the list
    assertEquals("Charging, Steady, all the time", selected());
    assertEquals("0x00 0xff\n", led());
  }

  // ---- quiet hours ----

  @Test public void quietHours() {
    list();
    press("menu");
    golden("quiet-usual");
    press("ok down");
    golden("quiet-off");
    front();
    press("down");
    golden("quiet-with-front-screen");
  }

  @Test public void quietHoursGoRound() {
    list();
    press("menu down right right"); // 23, 0, 1
    assertEquals("From, 01:00", selected());
    press("down left left left left left left left left"); // 7 down to 23
    assertEquals("To, 23:00", selected());
    assertEquals("1", state().get("lights/from"));
    assertEquals("23", state().get("lights/to"));
  }

  // ---- what the front screen gets to know ----

  /** With "My apps" its file follows the lights of each app; otherwise only the quiet hours. */
  @Test public void theFrontScreenFollows() {
    installSome();
    access(true);
    helper(VERSION);
    front("apps=@missed @sms com.whatsapp");
    open(LIST + " down down ok down right"); // SMS off
    assertTrue(state().get("front").contains("\napps=@missed com.whatsapp\n"));
    press("back menu ok");
    assertTrue(state().get("front").contains("\nquiet=\n"));
    press("ok");
    assertTrue(state().get("front").contains("\nquiet=23-7\n"));
  }

  @Test public void theFrontScreenDoesNotCare() {
    access(true);
    helper(VERSION);
    front();
    open(LIST + " down down ok down right");
    assertTrue(state().get("front").startsWith("id=7\n"));
  }

  // ---- keys ----

  @Config(sdk = 34)
  @Test public void keysAndTouchOfTheList() {
    installSome();
    table(this::list).everyKey().keys("up ok", "up ok back", "ok back", "down down ok back", "menu back")
      .taps(5, 45, 5, 47, 315, 101, 160, 103, 160, 381, 100, 384, 170, 384).golden("list-keys");
    table(() -> {
      access(false);
      open(LIST);
    }).everyKey().taps(160, 45, 160, 47, 160, 381, 100, 384, 170, 384).golden("list-keys-no-access");
    table(() -> {
      access(true);
      open(LIST);
    }).keys("ok", "ok back", "down ok", "up ok").taps(160, 60).golden("list-keys-no-helper");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchOfAdding() {
    installSome();
    table(() -> {
      list();
      press("up ok");
    }).everyKey().keys("down ok").taps(160, 45, 160, 47, 160, 103, 160, 157, 160, 159, 100, 384, 170, 384)
      .golden("add-keys");
    lights().edit().clear().commit();
    table(() -> {
      access(true);
      open(LIST + " up ok");
    }).keys("up up", "ok ok").golden("add-keys-no-helper");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchOfAnApp() {
    installSome();
    var t = table(() -> edit(6)).everyKey().keys("left left left left", "down down down down down down down down");
    for (int i = 1; i < 6; i++) {
      String to = "down ".repeat(i);
      t.keys(to + "left", to + "right", to + "ok", to + "menu");
    }
    t.keys("up left", "up right", "up ok", "up up left", "up up right", "up up ok");
    t.taps(14, 60, 16, 60, 72, 127, 74, 60, 160, 47, 160, 49, 304, 127, 306, 60);
    for (int i = 0; i < 5; i++) t.taps(150, 135 + i * 32, 250, 165 + i * 32, 100, 150 + i * 32);
    t.taps(160, 295, 160, 325, 160, 327, 160, 357, 160, 359, 100, 384, 170, 384).golden("edit-keys");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchOfTheOthers() {
    installSome();
    table(() -> edit(0)).taps(160, 292, 160, 295, 160, 326, 160, 330, 160, 357, 160, 360)
      .golden("edit-keys-calls");
    table(() -> edit(5)).keys("up", "up ok", "up up").taps(160, 338, 160, 340, 160, 379, 160, 381, 100, 384)
      .golden("edit-keys-battery-low");
    table(() -> {
      person(CHAT, "Mia");
      rule(CHAT + "/Mia", "1,0,0,0,0,1");
      edit(7);
    }).keys("up ok", "back", "down ok").taps(160, 345).golden("edit-keys-person");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchOfQuietHours() {
    var t = table(() -> {
      list();
      press("menu");
    }).everyKey();
    for (String to : new String[]{"down ", "up "}) t.keys(to + "left", to + "right", to + "ok", to + "back");
    t.taps(100, 60, 150, 47, 250, 101, 150, 103, 250, 157, 150, 159, 250, 213, 250, 215, 100, 384, 170, 384)
      .golden("quiet-keys");
  }
}
