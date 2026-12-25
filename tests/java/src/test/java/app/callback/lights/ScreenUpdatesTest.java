package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

/** The Updates page, and when GitHub is asked. */
public class ScreenUpdatesTest extends ScreenCase {
  private static final String UPDATES = "up ok",
    ASKED = "HEAD https://github.com/hozemigel/callback-lights/releases/latest, not followed";

  /** Updates are on, and this was the newest version when last asked, a moment ago. */
  private void checked(String latest) {
    updates().edit().putBoolean("on", true).putString("latest", latest).putBoolean("failed", false)
      .putLong("checked", System.currentTimeMillis()).commit();
  }

  private void release(String version) {
    internet.redirect = "https://github.com/hozemigel/callback-lights/releases/tag/v" + version;
  }

  /** "Checking..." shows for at least a moment, however fast the answer. */
  private void answered() {
    after(1200);
    until("an answer", () -> !texts().contains("Checking..."));
  }

  @Test public void off() {
    open(UPDATES);
    golden("updates-off");
    assertEquals("[]", internet.asked.toString());
  }

  @Test public void upToDate() {
    checked(VERSION);
    open(UPDATES);
    golden("updates-current");
  }

  @Test public void newAppWithoutTheHelper() {
    checked(NEWER);
    open(UPDATES + " down");
    golden("updates-app");
  }

  @Test public void newAppAndHelper() {
    helper(VERSION);
    checked(NEWER);
    open(UPDATES);
    golden("updates-helper");
  }

  /** Only the helper is behind: the same file, as it carries both. */
  @Test public void onlyTheHelperIsBehind() {
    helper(OLDER);
    checked(VERSION);
    open(UPDATES);
    shows("Lights 2.5.0 is out / Press OK to download app and helper");
  }

  /** The helper is newer than the release, the app is not. */
  @Test public void onlyTheAppIsBehind() {
    helper("2.7.0");
    checked(NEWER);
    open(UPDATES);
    shows("Lights 2.6.0 is out / Press OK to download /");
  }

  @Test public void failed() {
    internet.redirect = null;
    updates().edit().putBoolean("on", true).commit();
    open(UPDATES);
    answered();
    golden("updates-failed");
    assertEquals("{updates/failed=true, updates/on=true}", settings());
  }

  @Test public void turnedOn() {
    release(NEWER);
    internet.hold();
    open(UPDATES);
    press("ok");
    until("a request", () -> !internet.asked.isEmpty());
    after(5000);
    golden("updates-checking");
    assertEquals(16, redrawnAfter());
    press("down");
    assertEquals("Updates, On", selected()); // the only row while checking
    press("menu"); // nothing: it is being asked already
    internet.release();
    answered();
    shows("Lights 2.6.0 is out");
    assertEquals("[" + ASKED + "]", internet.asked.toString());
    assertEquals("{updates/checked=<now>, updates/failed=false, updates/latest=2.6.0, updates/on=true}",
      settings());
  }

  private String settings() {
    var s = state();
    s.keySet().removeIf(k -> !k.startsWith("updates/"));
    return s.toString();
  }

  @Test public void checkingShowsForAMoment() {
    release(VERSION);
    checked(VERSION);
    open(UPDATES);
    press("menu");
    until("a stored answer", () -> internet.asked.size() == 1);
    after(1150);
    shows("Checking...");
    after(60);
    until("an answer", () -> !texts().contains("Checking..."));
    shows("Up to date.");
  }

  /** The rows below are gone while checking, and with them the selection, until the next arrow key. */
  @Test public void checkingFromALowerRow() {
    release(NEWER);
    internet.hold();
    checked(NEWER);
    open(UPDATES);
    press("down down menu");
    assertEquals("Updates [Back|Check now] no row, Updates", where());
    internet.release();
    answered();
    assertEquals("Separate files, Not recommended. Opens GitHub", selected());
  }

  /** What stands behind the last slash has to look like a version. */
  @Test public void strangeAnswers() {
    updates().edit().putBoolean("on", true).putString("latest", VERSION)
      .putLong("checked", System.currentTimeMillis()).commit();
    open(UPDATES);
    String releases = "https://github.com/hozemigel/callback-lights/releases";
    for (String to : new String[]{releases, releases + "/tag/v2.x", releases + "/tag/", null}) {
      updates().edit().putBoolean("failed", false).commit();
      internet.redirect = to;
      press("menu");
      answered();
      assertTrue(to, updates().getBoolean("failed", false));
      assertEquals(VERSION, updates().getString("latest", ""));
    }
    internet.redirect = releases + "/tag/3.1";
    press("menu");
    answered();
    assertEquals("3.1", updates().getString("latest", ""));
    assertFalse(updates().getBoolean("failed", true));
  }

  @Test public void asksOnceADay() {
    release(VERSION);
    long day = 24 * 3600 * 1000L;
    checked(VERSION);
    open("");
    assertEquals("[]", internet.asked.toString());
    close();
    updates().edit().putLong("checked", System.currentTimeMillis() - day + 600_000).commit();
    open("");
    shows("Up to date");
    assertEquals("[]", internet.asked.toString());
    close();
    updates().edit().putLong("checked", System.currentTimeMillis() - day - 1000).commit();
    open("");
    shows("Checking...");
    answered();
    assertEquals("[" + ASKED + "]", internet.asked.toString());
    controller.pause().resume();
    assertEquals(1, internet.asked.size());
  }

  /** Only a check that worked counts for the day: after a failed one GitHub is asked on each opening. */
  @Test public void asksAgainAfterAFailure() {
    updates().edit().putBoolean("on", true).commit();
    open("");
    answered();
    controller.pause().resume();
    answered();
    assertEquals(2, internet.asked.size());
  }

  @Test public void neverAsksWhileOff() {
    updates().edit().putString("latest", NEWER).commit();
    open(UPDATES);
    press("menu");
    hides("2.6.0");
    assertEquals("[]", internet.asked.toString());
  }

  @Test public void noBrowser() {
    checked(NEWER);
    shadowOf((android.app.Application) phone.context()).checkActivities(true);
    open(UPDATES);
    press("down ok");
    assertEquals("No browser found", ShadowToast.getTextOfLatestToast());
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    release(VERSION);
    table(() -> {
      helper(VERSION);
      checked(NEWER);
      open(UPDATES);
    }).keys("up", "down", "left", "right", "ok", "enter", "back", "2", "m", "del", "volume")
      .keys("down ok", "down down ok", "down left", "down right", "down down down", "down back")
      .taps(150, 47, 199, 101, 201, 60, 100, 60, 5, 103, 319, 157, 160, 159, 160, 213, 160, 215, 100, 420)
      .golden("updates-keys");
    table(() -> {
      checked(NEWER);
      open(UPDATES);
    }).keys("down ok", "down down ok").golden("updates-keys-no-helper");
    table(() -> open(UPDATES)).keys("menu", "down", "up").taps(200, 120, 170, 420).golden("updates-keys-off");
    assertEquals("[]", internet.asked.toString());
  }

  @Test public void theRightKeyChecksNow() {
    release(VERSION);
    checked(NEWER);
    open(UPDATES);
    tap(170, 420);
    shows("Checking...");
    answered();
    shows("Up to date.");
    assertEquals(1, internet.asked.size());
  }
}
