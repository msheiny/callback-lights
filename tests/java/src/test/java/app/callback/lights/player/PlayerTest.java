package app.callback.lights.player;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.os.PowerManager;
import app.callback.lights.LedLog;
import app.callback.lights.LocalTime;
import app.callback.lights.TestPhone;
import app.callback.lights.rules.Rule;
import java.time.Duration;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowPowerManager;
import org.robolectric.shadows.ShadowSystemClock;

/** Every write to the LED file is compared: "0=ff 3=00" is light 0 to full, then light 3 off. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class PlayerTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();
  @org.junit.Rule public final LocalTime clock = new LocalTime();

  private static final int STEADY = 0, BLINK = 1, FADE = 2, CHASE = 3, SLOW = 0, NORMAL = 1, FAST = 2, S5 = 0,
    S15 = 1, UNTIL_READ = 4;
  private static final int MINUTE = 60000;
  private static final String AMBIENT = "@ambient";
  private LedLog leds;

  @Before public void noon() throws Exception {
    leds = new LedLog(phone.led());
    clock.set(12, 0);
  }

  @After public void close() throws Exception { leds.close(); }

  // ---- the app's classes, in one place ----

  private static Rule rule(int lamps, int mode, int time, int speed, int level) {
    Rule r = new Rule();
    r.lamps = lamps;
    r.mode = mode;
    r.time = time;
    r.speed = speed;
    r.level = level;
    return r;
  }

  private static Rule steady(int lamps, int time) { return rule(lamps, STEADY, time, NORMAL, 2); }

  private static Rule off(Rule r) {
    r.on = false;
    return r;
  }

  private void play(Rule r, String key) {
    player().play(r, key);
    idle();
  }

  private void ambient(Rule r) {
    player().setAmbient(r);
    idle();
  }

  private void stop(String key) {
    player().stop(key);
    idle();
  }

  private void read(String key) {
    player().markRead(key);
    idle();
  }

  private String playing() { return player().key; }
  private Player player() { return Player.get(phone.context()); }

  private static void idle() { shadowOf(Looper.getMainLooper()).idle(); }
  private static void pass(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }
  private static PowerManager.WakeLock wakeLock() { return ShadowPowerManager.getLatestWakeLock(); }
  private static boolean awake() { return wakeLock() != null && wakeLock().isHeld(); }

  // ---- what is written ----

  @Test public void writesLightAndBrightnessInHex() {
    play(rule(0b10001, STEADY, S5, NORMAL, 0), "a");
    assertEquals("0x00 0x18\n0x01 0x00\n0x02 0x00\n0x03 0x00\n0x04 0x18\n", leds.raw());
  }

  @Test public void brightness() {
    String[] level = {"18", "60", "ff"};
    for (int i = 0; i < 3; i++) {
      play(rule(4, STEADY, S5, NORMAL, i), "a");
      assertEquals(i == 0 ? "0=00 1=00 2=18 3=00 4=00" : "2=" + level[i], leds.next());
    }
  }

  @Test public void writesOnlyWhatChanges() {
    play(steady(0b00011, S5), "a");
    assertEquals("0=ff 1=ff 2=00 3=00 4=00", leds.next());
    play(steady(0b00110, S5), "b");
    assertEquals("0=00 2=ff", leds.next());
    play(steady(0b00110, S5), "c");
    assertEquals("", leds.next());
  }

  @Test public void steadyForSomeSeconds() {
    int[] seconds = {5, 15, 30, 60};
    for (int i = 0; i < 4; i++) {
      play(steady(2, i), "a");
      leds.next();
      pass(seconds[i] * 1000 - 1);
      assertEquals("", leds.next());
      assertEquals("a", playing());
      pass(1);
      assertEquals("1=00", leds.next());
      assertNull(playing());
    }
  }

  @Test public void blinks() {
    play(rule(0b01001, BLINK, S5, FAST, 2), "a");
    assertEquals("0=ff 1=00 2=00 3=ff 4=00", leds.next());
    pass(239);
    assertEquals("looks every 40 ms, so not yet at 220", "", leds.next());
    pass(1);
    assertEquals("0=00 3=00", leds.next());
    pass(199);
    assertEquals("", leds.next());
    pass(1);
    assertEquals("0=ff 3=ff", leds.next());
  }

  @Test public void blinksUntilTheEnd() {
    play(rule(1, BLINK, S5, SLOW, 2), "a");
    leds.next();
    pass(4999);
    assertEquals("0=00 0=ff 0=00 0=ff 0=00", leds.next());
    pass(1);
    assertEquals("already dark", "", leds.next());
    assertNull(playing());
    pass(MINUTE);
    assertEquals("", leds.next());
  }

  @Test public void fades() {
    play(rule(1, FADE, S5, FAST, 2), "a");
    assertEquals("0=00 1=00 2=00 3=00 4=00", leds.next());
    pass(480);
    assertEquals("0=14 0=4b 0=92 0=d3 0=fa 0=d3 0=92 0=4b 0=14 0=00 0=14", leds.next());
  }

  @Test public void chasesDownThenUp() {
    play(rule(0b11111, CHASE, S15, FAST, 1), "a");
    assertEquals("0=60 1=00 2=00 3=00 4=00", leds.next());
    pass(1200);
    assertEquals("0=00 1=60 1=00 2=60 2=00 3=60 3=00 4=60 0=60 4=00", leds.next());
  }

  @Test public void triesAgainAfterAWriteThatFailed() throws Exception {
    leds.close();
    assertTrue(phone.led().delete());
    assertTrue(phone.led().mkdir());
    play(steady(1, UNTIL_READ), "a");
    assertEquals("a", playing());
    assertTrue(phone.led().delete());
    assertTrue(phone.led().createNewFile());
    leds = new LedLog(phone.led());
    pass(MINUTE - 1);
    assertEquals("", leds.next());
    pass(1);
    assertEquals("0=ff 1=00 2=00 3=00 4=00", leds.next());
  }

  @Test public void knowsWhetherItCanWrite() {
    assertTrue(player().canReachLamps());
    assertTrue(phone.led().delete());
    assertFalse(player().canReachLamps());
  }

  // ---- what plays ----

  @Test public void aRuleThatIsOffOrDarkDoesNotPlay() {
    play(off(steady(1, S5)), "a");
    assertNull(playing());
    play(steady(0, S5), "a");
    assertNull(playing());
    play(steady(0, S5), "test");
    assertNull(playing());
    assertEquals("", leds.next());
  }

  @Test public void theNewestWins() {
    play(steady(1, UNTIL_READ), "a");
    leds.next();
    play(steady(2, S5), "b");
    assertEquals("b", playing());
    assertEquals("0=00 1=ff", leds.next());
    pass(5000);
    assertEquals("the one before does not come back", "1=00", leds.next());
    assertNull(playing());
  }

  @Test public void playingAgainStartsOver() {
    play(steady(1, S5), "a");
    pass(4000);
    play(steady(1, S5), "a");
    leds.next();
    pass(4999);
    assertEquals("", leds.next());
    pass(1);
    assertEquals("0=00", leds.next());
  }

  @Test public void nothingInterruptsARingingCall() {
    play(steady(31, UNTIL_READ), "@call");
    leds.next();
    play(steady(1, S5), "a");
    play(steady(1, S5), "test");
    ambient(steady(1, UNTIL_READ));
    assertEquals("@call", playing());
    assertEquals("", leds.next());
    play(steady(1, UNTIL_READ), "@call");
    assertEquals("only another call", "1=00 2=00 3=00 4=00", leds.next());
    play(steady(1, S5), "@call/Ann");
    assertEquals("@call", playing());
  }

  @Test public void stopsOnlyWhatItNames() {
    play(steady(0b101, UNTIL_READ), "a");
    leds.next();
    stop("b");
    stop(AMBIENT);
    assertEquals("a", playing());
    assertEquals("", leds.next());
    stop("a");
    assertNull(playing());
    assertEquals("0=00 2=00", leds.next());
    stop("a");
    assertEquals("", leds.next());
  }

  @Test public void stoppingBeforeAnythingPlayedDoesNothing() {
    stop("a");
    read("a");
    assertEquals("", leds.next());
  }

  @Test public void readingEndsOnlyWhatLastsUntilRead() {
    play(steady(1, S15), "a");
    read("a");
    assertEquals("a", playing());
    play(steady(1, UNTIL_READ), "a");
    read("b");
    assertEquals("a", playing());
    read("a");
    assertNull(playing());
  }

  // ---- how long ----

  @Test public void untilReadLastsButStopsMoving() {
    play(rule(0b11, CHASE, UNTIL_READ, SLOW, 2), "a");
    pass(10 * MINUTE);
    leds.next();
    assertTrue(awake());
    // At ten minutes one light is on, at the next look both are.
    pass(39);
    assertEquals("", leds.next());
    pass(1);
    assertEquals("1=ff", leds.next());
    assertFalse("the phone may sleep", awake());
    pass(10L * 60 * MINUTE); // quiet hours are eleven hours away
    assertEquals("", leds.next());
    assertEquals("a", playing());
    stop("a");
    assertEquals("0=00 1=00", leds.next());
  }

  @Test public void lowBatteryEndsAfterTenMinutes() {
    play(steady(2, UNTIL_READ), "@low");
    pass(10 * MINUTE - 1);
    assertEquals("@low", playing());
    pass(1);
    assertNull(playing());
    play(steady(2, S5), "@low");
    pass(5000);
    assertNull(playing());
  }

  @Test public void aTestIsShortAndPlaysEvenWhatIsOff() {
    play(off(steady(2, UNTIL_READ)), "test");
    assertEquals("0=00 1=ff 2=00 3=00 4=00", leds.next());
    pass(14999);
    assertEquals("test", playing());
    pass(1);
    assertNull(playing());
    play(steady(2, S5), "test");
    pass(5000);
    assertNull(playing());
  }

  // ---- quiet hours ----

  @Test public void quietHours() {
    clock.set(23, 0);
    play(steady(1, S5), "a");
    assertNull(playing());
    play(steady(1, S5), "@call");
    assertNull(playing());
    assertEquals("", leds.next());
    play(steady(1, S5), "test");
    assertEquals("a test always plays", "test", playing());
  }

  @Test public void playingDoesNotReachIntoQuietHours() {
    clock.set(22, 57);
    play(steady(1, UNTIL_READ), "a");
    pass(3 * MINUTE - 1);
    assertEquals("a", playing());
    pass(1);
    assertNull(playing());
    clock.set(22, 59);
    play(steady(1, S5), "a");
    pass(5000);
    assertNull(playing());
  }

  // ---- charging ----

  @Test public void chargingShowsWhileNothingElsePlays() {
    ambient(steady(8, UNTIL_READ));
    assertEquals(AMBIENT, playing());
    assertEquals("its lights are cleared first", "0=00 1=00 2=00 3=00 4=00 3=ff", leds.next());
    play(steady(1, S5), "a");
    assertEquals("0=ff 3=00", leds.next());
    pass(4999);
    assertEquals("", leds.next());
    pass(1);
    assertEquals("0=00 3=ff", leds.next());
    assertEquals(AMBIENT, playing());
    ambient(null);
    assertEquals("3=00", leds.next());
    assertNull(playing());
  }

  @Test public void chargingWaitsForWhatPlays() {
    play(steady(1, S5), "a");
    leds.next();
    ambient(steady(8, UNTIL_READ));
    assertEquals("a", playing());
    assertEquals("", leds.next());
    pass(5000);
    assertEquals("0=00 3=ff", leds.next());
    play(steady(1, S5), "a");
    ambient(null);
    assertEquals("a", playing());
    pass(5000);
    assertNull(playing());
  }

  @Test public void chargingKeepsMoving() {
    ambient(rule(1, BLINK, UNTIL_READ, SLOW, 2));
    pass(20 * MINUTE);
    assertTrue(awake());
    leds.next();
    pass(1800);
    assertEquals("one off and one on, as from the start", 2, leds.next().split(" ").length);
  }

  @Test public void chargingIsDarkInQuietHoursAndComesBack() {
    clock.set(22, 58);
    ambient(steady(8, UNTIL_READ));
    leds.next();
    pass(2 * MINUTE - 1);
    assertEquals("", leds.next());
    clock.set(23, 0);
    pass(1);
    assertEquals("3=00", leds.next());
    assertNull(playing());
    pass(5 * MINUTE);
    assertEquals("looks every five minutes", "", leds.next());
    clock.set(7, 0);
    pass(5 * MINUTE - 1);
    assertEquals("", leds.next());
    pass(1);
    assertEquals("3=ff", leds.next());
    assertEquals(AMBIENT, playing());
  }

  // ---- keeping the phone awake ----

  @Test public void staysAwakeTwoSecondsLongerThanItPlays() {
    play(steady(1, S5), "a");
    assertEquals("lights:play", shadowOf(wakeLock()).getTag());
    // The clock moves on, but the player does not get to run.
    ShadowSystemClock.advanceBy(Duration.ofMillis(7000));
    assertTrue(awake());
    ShadowSystemClock.advanceBy(Duration.ofMillis(1));
    assertFalse(awake());
  }

  @Test public void staysAwakeAtMostTenMinutes() {
    play(steady(1, UNTIL_READ), "a");
    ShadowSystemClock.advanceBy(Duration.ofMillis(10 * MINUTE + 2000));
    assertTrue(awake());
    ShadowSystemClock.advanceBy(Duration.ofMillis(1));
    assertFalse(awake());
  }

  @Test public void sleepsOnceItIsOff() {
    play(steady(1, S5), "a");
    play(steady(2, S5), "b");
    PowerManager.WakeLock first = wakeLock();
    pass(5000);
    assertFalse(awake());
    play(steady(1, UNTIL_READ), "a");
    assertSame(first, wakeLock());
    assertTrue(awake());
    stop("a");
    assertFalse(awake());
  }

  @Test public void chargingKeepsAwakeOnlyToMove() {
    ambient(steady(1, UNTIL_READ));
    assertFalse(awake());
    ambient(rule(1, FADE, UNTIL_READ, SLOW, 0));
    ShadowSystemClock.advanceBy(Duration.ofDays(2));
    assertTrue(awake());
    ambient(null);
    assertFalse(awake());
  }

  // ---- the log ----

  @Test public void logsTheAppButNotTheRestOfTheKey() {
    ShadowLog.clear();
    play(steady(3, S5), "0|com.example|7|+381601234567|10001");
    play(steady(3, S5), "@sms");
    StringBuilder s = new StringBuilder();
    for (ShadowLog.LogItem i : ShadowLog.getLogsForTag("Lights")) s.append(i.msg).append('\n');
    assertEquals("play com.example lamps=3 mode=0 ms=5000\nplay @sms lamps=3 mode=0 ms=5000\n", s.toString());
  }
}
