package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.view.KeyEvent;
import android.view.MotionEvent;
import org.junit.Test;

/** Coming, going, and keys and touches that are not a plain press. */
public class ScreenLifecycleTest extends ScreenCase {
  /** The helper needs its folder even before Lights may see notifications. */
  @Test public void makesTheFolderForTheHelper() {
    open("");
    assertTrue(phone.file("events").isDirectory());
  }

  /** Nobody else reads these without access, and phone numbers do not stay behind. */
  @Test public void removesNumbersWithoutAccess() {
    phone.helper("caller", "123");
    phone.helper("sender", "456");
    phone.helper("call", "none");
    open("");
    assertEquals("[events/call, show]", state().keySet().toString());
  }

  @Test public void leavesNumbersToTheListener() {
    access(true);
    phone.helper("caller", "123");
    open("");
    assertTrue(state().containsKey("events/caller"));
  }

  @Test public void staysOnItsPage() {
    installSome();
    access(true);
    helper(VERSION);
    open("down ok ok down down");
    String before = draw();
    controller.pause().stop();
    idle();
    controller.restart().start().resume();
    idle();
    assertEquals(before, draw());
  }

  /** The list is read again on coming back, with the same row or the last one. */
  @Test public void readsTheListAgain() {
    installSome();
    access(true);
    helper(VERSION);
    open("down ok up");
    assertEquals("Add to list, 2 not in the list", selected());
    controller.pause();
    shadowOf(phone.context().getPackageManager()).deletePackage(MAIL);
    controller.resume();
    assertEquals("Add to list, 2 not in the list", selected());
    install("org.new", "New", false, true);
    install("org.newer", "Newer", false, true);
    controller.pause().resume();
    assertEquals("New, No lights", selected());
  }

  @Test public void accessTakenAway() {
    access(true);
    helper(VERSION);
    open("down ok ok");
    controller.pause();
    access(false);
    controller.resume();
    shows("Lights has to see notifications.");
    press("down right");
    assertFalse(state().containsKey("lights/r:@call"));
    press("menu");
    assertEquals("", led());
    press("back");
    shows("Lights has to see notifications.");
    press("back");
    assertEquals("Lights", title());
  }

  /** Each page about notifications says so, and takes no typing. */
  @Test public void accessTakenAwayAnywhere() {
    installSome();
    for (String keys : new String[]{"down ok", "down ok ok", "down ok menu", "down ok up ok",
      "down ok ok up up ok"}) {
      forget();
      access(true);
      helper(VERSION);
      open(keys);
      controller.pause();
      access(false);
      controller.resume();
      assertEquals(keys, "Notifications [Back|] no row, To light up when a message comes,", where());
      String before = draw();
      press("2 right down");
      assertEquals(keys, before, draw());
    }
  }

  @Test public void startsOnTheMenuAgain() {
    helper(VERSION);
    open("down down ok");
    controller = controller.recreate();
    attach(controller.get());
    assertEquals("Lights [Exit|] Front screen, Off", where());
    press("down down ok down right");
    assertEquals("Sound out, Speaker", selected());
  }

  @Test public void twoInARow() {
    open("ok");
    close();
    open("");
    assertEquals("Lights", title());
    assertEquals("", state().get("show"));
  }

  /** A search that is answered after Lights was closed is dropped without harm. */
  @Test public void closedWhileChecking() {
    updates().edit().putBoolean("on", true).commit();
    internet.redirect = "x/tag/v" + NEWER;
    internet.hold();
    open("");
    until("a request", () -> !internet.asked.isEmpty());
    close();
    internet.release();
    until("the answer", () -> updates().contains("latest"));
    idle();
    open("");
    shows("Lights 2.6.0 is out");
  }

  /** Back works on release, or the release would land in whatever is behind Lights. */
  @Test public void backWorksOnRelease() {
    open("ok");
    long t = android.os.SystemClock.uptimeMillis();
    assertTrue(send(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN, 0, t));
    assertEquals("Front screen", title());
    assertTrue(send(KeyEvent.KEYCODE_BACK, KEY_UP, 0, t));
    assertEquals("Lights", title());
    assertFalse(main.isFinishing());
    hold("back");
    assertFalse(main.isFinishing());
    press("back");
    assertTrue(main.isFinishing());
  }

  /** The arrows repeat while held; OK and the right key do not. */
  @Test public void heldKeys() {
    access(true);
    helper(VERSION);
    open("");
    hold("down");
    assertEquals("Battery, 71 %, using 123 mA", selected());
    hold("up");
    assertEquals("Front screen, Off", selected());
    press("down ok menu down");
    hold("right");
    assertEquals("From, 02:00", selected());
    hold("left");
    assertEquals("From, 23:00", selected());
    press("up");
    hold("ok");
    assertEquals("Quiet hours, Off", selected());
    hold("enter");
    assertEquals("Quiet hours, On", selected());
    press("back ok");
    hold("menu");
    assertEquals("Stop", rightKey());
  }

  @Test public void onlyLiftingTheFingerCounts() {
    open("");
    for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_DOWN,
      MotionEvent.ACTION_MOVE}) {
      assertTrue(touch(action, 160, 60));
      assertEquals("Lights", title());
    }
    assertTrue(touch(MotionEvent.ACTION_UP, 160, 60));
    assertEquals("Front screen", title());
  }

  /** Without this Android would use the first arrow key only to leave touch mode. */
  @Test public void thePageHasTheFocus() {
    open("");
    var view = ((android.view.ViewGroup) main.findViewById(android.R.id.content)).getChildAt(0);
    assertTrue(view.hasFocus() && view.isFocusableInTouchMode());
    assertFalse(view.getDefaultFocusHighlightEnabled());
  }
}
