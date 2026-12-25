package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;

/** What the helper, GitHub or the player changes while a page is being drawn shows a moment later. */
public class ScreenMidFrameTest extends ScreenCase {
  private static final String UPDATES = "up ok";
  private static final String TWEAKS = "down down ok";
  private static final String BLINK_IN_MAIL = "3,1,0,1,2,1";

  /** Opens a page and waits until nothing that was drawn before asks for another frame. */
  private void openAndSettle(String keys) {
    open(keys);
    settle(3000);
  }

  private void settle(long millis) {
    after(millis);
    redrawn();
  }

  /** The answer is there, but "Checking..." still shows for its least time, which ends in the middle of a frame. */
  @Test public void checkingForUpdatesEnds() {
    internet.hold();
    internet.redirect = "https://github.com/hozemigel/callback-lights/releases/tag/v" + NEWER;
    updates().edit().putBoolean("on", true).putLong("checked", System.currentTimeMillis()).commit();
    openAndSettle(UPDATES);
    press("menu");
    until("a request", () -> !internet.asked.isEmpty());
    settle(1000);
    internet.release();
    until("the end of the check", this::redrawn);
    shows("Checking...");
    settle(100);
    changesWhileDrawn("Checking...", () -> after(200));
    shows("Lights 2.6.0 is out");
  }

  private void frontScreenFails(String words) {
    helper(VERSION);
    front();
    phone.helper("front", "off 6");
    openAndSettle("ok");
    changesWhileDrawn(words, () -> phone.helper("front", "failed 7"));
    shows("It turned itself off: the");
  }

  @Test public void theFrontScreenFailsAsItsRowsAreDrawn() { frontScreenFails("Signal, Wi-Fi"); }

  @Test public void theFrontScreenFailsAsTheLastWordsAreDrawn() { frontScreenFails("all, and what the keys do."); }

  private void aTestEnds(String words) {
    install(MAIL, "Mail", false, true);
    access(true);
    lights().edit().putString("r:" + MAIL, BLINK_IN_MAIL).commit();
    openAndSettle("down ok down ok");
    press("menu");
    assertEquals("Stop", rightKey());
    settle(700); // between two blinks
    changesWhileDrawn(words, () -> after(20_000));
    assertEquals("Test", rightKey());
  }

  @Test public void aTestEndsAsTheLightsAreDrawn() { aTestEnds("Orange"); }

  @Test public void aTestEndsAsTheLastRowIsDrawn() { aTestEnds("Remove from list"); }

  /** The phone's own switch for the keypad light only counts once the helper has done what was chosen. */
  @Test public void theHelperIsDoneWithATweak() {
    helper(VERSION);
    phone.helper("keypad-switch", "off");
    TestPhone.write(phone.file("keypad-light"), "5 7");
    open(TWEAKS);
    press("down down");
    shows("Keypad light / 5 %");
    settle(3000);
    changesWhileDrawn("Some home routers", () -> phone.helper("keypad-light", "5 7"));
    shows("Keypad light / Off");
  }

  @Test public void theHelperIsInstalled() {
    openAndSettle("up up ok");
    changesWhileDrawn("Needs internet", () -> helper(VERSION));
    shows("The helper 2.5.0 is installed.");
  }
}
