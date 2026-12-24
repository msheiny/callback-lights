package app.callback.lights.helper;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.SharedPreferences;
import android.os.FileObserver;
import android.os.Looper;
import app.callback.lights.AddressBook;
import app.callback.lights.LocalTime;
import app.callback.lights.TestPhone;
import app.callback.lights.player.PlayerAccess;
import java.io.File;
import java.time.Duration;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;

/**
 * What plays is written as "key lamps". Everyone's rule for calls lights 31, missed calls 1, SMS 16, charging 1,
 * full 8, low 2.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class EventsTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();
  @org.junit.Rule public final LocalTime clock = new LocalTime();

  private static final String CHARGING = "@ambient 1", FULL = "@ambient 8";

  @Before public void noon() { clock.set(12, 0); }

  // ---- the app's classes, in one place ----

  private HelperEvents events() { return HelperEvents.get(phone.context()); }
  private HelperFiles files() { return new HelperFiles(phone.context()); }
  private void start() { events().start(); }

  private void arrived(String name) {
    new EventWatcher(files(), events()::handle).onEvent(FileObserver.MOVED_TO, name);
  }

  /** The helper puts this file in the folder, and the app is told. */
  private void event(String name, String value) {
    phone.helper(name, value);
    arrived(name);
  }

  private void inTheFolder(String name) { events().watcher.onEvent(FileObserver.MOVED_TO, name); }

  private String playing() {
    shadowOf(Looper.getMainLooper()).idle();
    return PlayerAccess.playing(phone.context());
  }

  private void person(String key, String name, String rule) {
    prefs().putString("n:" + key, name).putString("r:" + key, rule).commit();
  }

  private SharedPreferences.Editor prefs() { return phone.context().getSharedPreferences("lights", 0).edit(); }
  private File inbox(String name) { return new File(new File(phone.context().getFilesDir(), "events"), name); }
  private static void pass(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

  // ---- the folder ----

  @Test public void theHelperIsThereWhenItsFileIs() {
    assertFalse(files().isHelperInstalled());
    phone.helper("helper", "");
    assertTrue(files().isHelperInstalled());
  }

  @Test public void readsTheFirstLine() {
    File f = phone.file("x");
    assertEquals("", HelperFiles.firstLine(f));
    TestPhone.write(f, " a b \nc");
    assertEquals("a b", HelperFiles.firstLine(f));
    TestPhone.write(f, "");
    assertEquals("", HelperFiles.firstLine(f));
    assertTrue(f.delete());
    assertTrue(f.mkdir());
    assertEquals("", HelperFiles.firstLine(f));
  }

  @Test public void startClearsNumbersLeftBehind() {
    for (String n : new String[]{"caller", "sender", "missed"}) phone.helper(n, "on");
    TestPhone.write(phone.file("number"), "+381");
    start();
    assertFalse(inbox("caller").exists());
    assertFalse(inbox("sender").exists());
    assertFalse(phone.file("number").exists());
    assertTrue(inbox("missed").exists());
    assertEquals("and plays nothing old", "", playing());
  }

  @Test public void startMakesTheFolderAndListens() {
    start();
    assertTrue(inbox("").isDirectory());
    FileObserver first = events().watcher;
    start();
    assertSame(first, events().watcher);
    phone.helper("sms", "1");
    inTheFolder("sms");
    assertEquals("@sms 16", playing());
    inTheFolder(null);
    assertEquals("@sms 16", playing());
  }

  @Test public void numbersDoNotStayBehind() {
    event("caller", "+381 60");
    assertFalse(inbox("caller").exists());
    assertFalse(phone.file("number").exists());
    assertEquals("+381 60", events().caller);
    arrived("caller");
    assertEquals("already taken", "+381 60", events().caller);
    event("sender", "+381 61");
    assertFalse(inbox("sender").exists());
    assertFalse(phone.file("number").exists());
    event("sms", "1");
    assertTrue("only numbers are removed", inbox("sms").exists());
  }

  @Test public void numbersAreNotLogged() {
    ShadowLog.clear();
    event("caller", "+381 60");
    event("sender", "+381 61");
    event("sms", "7");
    StringBuilder s = new StringBuilder();
    for (ShadowLog.LogItem i : ShadowLog.getLogsForTag("Lights"))
      if (i.msg.startsWith("event")) s.append(i.msg).append('\n');
    assertEquals("event caller\nevent sender\nevent sms 7\n", s.toString());
  }

  @Test public void otherFilesPlayNothing() {
    for (String n : new String[]{"helper", "wifi", "blue", "sound", "route", "bluetooth", "battery-stats", "front",
      "keypad-light", "keypad-switch", "unknown"}) {
      event(n, "on");
      assertEquals(n, "", playing());
    }
  }

  // ---- calls ----

  @Test public void lightsWhileRinging() {
    event("call", "ringing");
    assertEquals("@call 31", playing());
    pass(3600_000);
    assertEquals("@call 31", playing());
    event("call", "active");
    assertEquals("", playing());
    event("call", "none");
    assertEquals("", playing());
  }

  @Test public void aMissedCall() {
    event("call", "ringing");
    event("missed", "on");
    assertEquals("the phone still rings", "@call 31", playing());
    event("call", "none");
    assertEquals("@missed 1", playing());
    event("missed", "off");
    assertEquals("", playing());
    event("missed", "on");
    assertEquals("@missed 1", playing());
    event("missed", "");
    assertEquals("anything but on is seen", "", playing());
  }

  @Test public void anOlderMissedCallComesBackOnlyAfterRingingToNone() {
    phone.helper("missed", "on");
    event("call", "none");
    assertEquals("did not ring", "", playing());
    event("call", "ringing");
    event("call", "active");
    event("call", "none");
    assertEquals("was answered", "", playing());
    event("call", "ringing");
    event("call", "none");
    assertEquals("@missed 1", playing());
    phone.helper("missed", "off");
    event("call", "ringing");
    event("call", "none");
    assertEquals("", playing());
  }

  // ---- whose call or SMS ----

  private void ann() {
    AddressBook.install().add("Ann", "060 123 4567").add("Bea", "060 765 4321");
    person("@call/Ann", "Ann", "2,0,4,1,1,1");
    person("@missed/Ann", "Ann", "4,0,4,1,1,1");
    person("@sms/Ann", "Ann", "8,0,1,1,1,1");
  }

  @Test public void aCallerWithLightsOfTheirOwn() {
    ann();
    event("caller", "+381 60 123 4567");
    assertEquals("", playing());
    event("call", "ringing");
    assertEquals("@call 2", playing());
    event("missed", "on");
    event("call", "none");
    assertEquals("@missed 4", playing());
    event("caller", "060 765 4321");
    event("call", "ringing");
    assertEquals("@call 31", playing());
  }

  @Test public void theNumberMayComeAfterTheRinging() {
    ann();
    event("call", "ringing");
    assertEquals("@call 31", playing());
    event("caller", "060 765 4321");
    assertEquals("@call 31", playing());
    event("caller", "060 123 4567");
    assertEquals("@call 2", playing());
  }

  @Test public void aPersonWhoseLightsAreOff() {
    ann();
    prefs().putString("r:@call/Ann", "2,0,4,1,1,0").putString("r:@sms/Ann", "8,0,1,1,1,0").commit();
    event("call", "ringing");
    event("caller", "060 123 4567");
    assertEquals("", playing());
    event("call", "none");
    event("sms", "1");
    assertEquals("@sms 16", playing());
    event("sender", "060 123 4567");
    assertEquals("", playing());
  }

  @Test public void theCallerIsRememberedUntilTheNextOne() {
    ann();
    event("caller", "060 123 4567");
    event("missed", "on");
    assertEquals("@missed 4", playing());
    event("caller", "");
    event("missed", "on");
    assertEquals("@missed 1", playing());
  }

  @Test public void sms() {
    event("sms", "1");
    assertEquals("@sms 16", playing());
    pass(14999);
    assertEquals("@sms 16", playing());
    pass(1);
    assertEquals("", playing());
  }

  @Test public void aSenderWithLightsOfTheirOwn() {
    ann();
    event("sms", "1");
    event("sender", "+381 60 123 4567");
    assertEquals("@sms 8", playing());
    event("sms", "2");
    assertEquals("the sender comes after each SMS", "@sms 16", playing());
    event("sender", "060 765 4321");
    assertEquals("@sms 16", playing());
  }

  @Test public void unlockingReadsTheSms() {
    prefs().putString("r:@sms", "16,0,4,1,1,1").commit();
    event("sms", "1");
    event("lock", "locked");
    assertEquals("@sms 16", playing());
    event("lock", "unlocked");
    assertEquals("", playing());
    prefs().putString("r:@sms", "16,0,2,1,1,1").commit();
    event("sms", "1");
    event("lock", "unlocked");
    assertEquals("one that lasts some seconds plays on", "@sms 16", playing());
    event("missed", "on");
    event("lock", "unlocked");
    assertEquals("missed calls stay", "@missed 1", playing());
  }

  @Test public void whatIsOffTheListDoesNotPlay() {
    ann();
    SharedPreferences.Editor e = prefs();
    for (String k : new String[]{"@call", "@missed", "@sms", "@low", "@charge", "@full"})
      e.putBoolean("l:" + k, false);
    e.commit();
    event("caller", "060 123 4567");
    event("call", "ringing");
    assertEquals("", playing());
    event("missed", "on");
    assertEquals("", playing());
    event("sms", "1");
    assertEquals("", playing());
    event("sender", "060 123 4567");
    assertEquals("", playing());
    event("battery", "low");
    assertEquals("", playing());
    event("charger", "on");
    assertEquals("", playing());
    event("battery", "full");
    assertEquals("", playing());
  }

  // ---- battery ----

  private String startWith(String status, String capacity) {
    if (status != null) phone.battery("status", status);
    if (capacity != null) phone.battery("capacity", capacity);
    start();
    return playing();
  }

  @Test public void startsWhileCharging() { assertEquals(CHARGING, startWith("Charging", "99")); }
  @Test public void startsWhenFull() { assertEquals(FULL, startWith("Full", "99")); }
  @Test public void startsAtAHundredPercent() { assertEquals(FULL, startWith("Charging", "100")); }
  @Test public void startsWithoutACapacity() { assertEquals(CHARGING, startWith("Charging", null)); }
  @Test public void startsOffTheCable() { assertEquals("", startWith("Discharging", "100")); }
  /** The cable is in, but the phone does not charge. */
  @Test public void startsWhileNotCharging() {
    assertEquals("", startWith("Not charging", "100"));
  }

  @Test public void startsWithoutABattery() { assertEquals("", startWith(null, null)); }

  @Test public void startingDoesNotAnnounceTheCharger() {
    prefs().putString("r:@charge", "1,0,1,1,1,1").commit();
    assertEquals("", startWith("Charging", "50"));
    event("charger", "on");
    assertEquals("nor does the same news again", "", playing());
  }

  @Test public void chargesUntilUnplugged() {
    event("charger", "on");
    assertEquals(CHARGING, playing());
    event("battery", "ok");
    assertEquals(CHARGING, playing());
    event("battery", "full");
    assertEquals(FULL, playing());
    event("battery", "ok");
    assertEquals("stays full at 99 %", FULL, playing());
    event("charger", "on");
    assertEquals(FULL, playing());
    event("charger", "off");
    assertEquals("", playing());
    event("charger", "on");
    assertEquals(CHARGING, playing());
  }

  @Test public void fullMeansNothingOffTheCable() {
    event("battery", "full");
    assertEquals("", playing());
    event("charger", "on");
    assertEquals(CHARGING, playing());
  }

  @Test public void aRuleForSomeSecondsPlaysOncePerChange() {
    prefs().putString("r:@charge", "4,0,0,1,1,1").putString("r:@full", "16,0,0,1,1,1").commit();
    event("charger", "on");
    assertEquals("@charge 4", playing());
    pass(5000);
    assertEquals("", playing());
    event("charger", "on");
    assertEquals("", playing());
    event("battery", "full");
    assertEquals("@full 16", playing());
    event("charger", "off");
    assertEquals("", playing());
  }

  @Test public void chargingWithItsLightsOff() {
    prefs().putString("r:@charge", "1,0,4,1,1,0").commit();
    event("charger", "on");
    assertEquals("", playing());
    event("battery", "full");
    assertEquals(FULL, playing());
  }

  @Test public void aChangedRuleShowsAtOnce() {
    event("charger", "on");
    prefs().putString("r:@charge", "3,0,4,1,1,1").commit();
    events().ruleChanged("@charge");
    assertEquals("@ambient 3", playing());
    prefs().putString("r:@charge", "3,0,0,1,1,1").commit();
    events().ruleChanged("@charge");
    assertEquals("one for some seconds waits for the next change", "", playing());
  }

  @Test public void lowBattery() {
    event("battery", "low");
    assertEquals("@low 2", playing());
    pass(15000);
    assertEquals("", playing());
    event("battery", "empty");
    assertEquals("@low 2", playing());
    event("battery", "ok");
    assertEquals("plays on", "@low 2", playing());
    event("charger", "on");
    assertEquals("the charger ends it", CHARGING, playing());
    event("battery", "low");
    assertEquals("not on the cable", CHARGING, playing());
    event("charger", "off");
    event("battery", "LOW");
    assertEquals("", playing());
  }

  @Test public void chargingComesBackAfterAnSms() {
    event("charger", "on");
    event("sms", "1");
    assertEquals("@sms 16", playing());
    pass(15000);
    assertEquals(CHARGING, playing());
  }
}
