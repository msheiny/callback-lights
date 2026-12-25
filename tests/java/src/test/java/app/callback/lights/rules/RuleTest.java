package app.callback.lights.rules;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import app.callback.lights.LocalTime;
import app.callback.lights.TestPhone;
import java.util.stream.Collectors;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class RuleTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();
  @org.junit.Rule public final LocalTime clock = new LocalTime();

  // ---- the app's classes, in one place ----

  private SharedPreferences prefs() { return phone.context().getSharedPreferences("lights", 0); }
  private void stored(String key, String value) { prefs().edit().putString(key, value).commit(); }
  private String stored(String key) { return prefs().getString(key, null); }
  private RuleStore rules() { return new RuleStore(phone.context()); }
  private Rule load(String key) { return rules().load(key); }
  private String loaded(String key) { return describe(load(key)); }
  private String find(String pkg, String id, String name) { return rules().findPerson(pkg, id, name); }
  private void addPerson(String key, String name) { rules().savePerson(key, name); }

  private String people(String pkg) {
    return rules().people(pkg).stream().map(p -> p.key + "=" + p.name).collect(Collectors.joining(" "));
  }

  private Boolean listed(String pkg) { return rules().listed(pkg); }
  private boolean own(String pkg) { return rules().hasRule(pkg); }
  private String quietHours() { return new QuietHours(phone.context()).format(); }
  private long untilQuiet() { return new QuietHours(phone.context()).millisUntilStart(); }

  private static long untilQuiet(int from, int to, int hour, int minute) {
    return QuietHours.millisUntilStart(from, to, hour * 60 + minute);
  }

  private static String time(int t, String key) { return RuleLabels.time(t, key); }

  private static Rule rule(int lamps, int mode, int time, int speed, int level, boolean on) {
    Rule r = new Rule();
    r.lamps = lamps;
    r.mode = mode;
    r.time = time;
    r.speed = speed;
    r.level = level;
    r.on = on;
    return r;
  }

  private static Rule moving(int lamps, int mode, int speed) { return rule(lamps, mode, 1, speed, 1, true); }

  private static String describe(Rule r) {
    return "lamps=" + r.lamps + " mode=" + r.mode + " time=" + r.time + " speed=" + r.speed + " level=" + r.level
      + " on=" + r.on;
  }

  private void quiet(boolean on, int from, int to) {
    prefs().edit().putBoolean("quiet", on).putInt("from", from).putInt("to", to).commit();
  }

  // ---- loading and saving ----

  @Test public void startsWithTheseSettings() {
    assertEquals("lamps=0 mode=0 time=1 speed=1 level=1 on=true", loaded("com.example"));
    assertEquals("lamps=8 mode=1 time=1 speed=1 level=1 on=true", loaded("com.whatsapp"));
    assertEquals("lamps=31 mode=3 time=4 speed=2 level=1 on=true", loaded("@call"));
    assertEquals("lamps=1 mode=1 time=4 speed=0 level=1 on=true", loaded("@missed"));
    assertEquals("lamps=2 mode=1 time=1 speed=1 level=1 on=true", loaded("@low"));
    assertEquals("lamps=16 mode=1 time=1 speed=1 level=1 on=true", loaded("@sms"));
    assertEquals("lamps=1 mode=2 time=4 speed=0 level=0 on=true", loaded("@charge"));
    assertEquals("lamps=8 mode=0 time=4 speed=1 level=0 on=true", loaded("@full"));
    assertEquals("a person has none of the app's", "lamps=0 mode=0 time=1 speed=1 level=1 on=true",
      loaded("@call/Ann"));
  }

  @Test public void savesInThisFormat() {
    rules().save("com.example", rule(31, 3, 4, 2, 0, true));
    rules().save("com.example/id 7", rule(1, 0, 0, 1, 2, false));
    assertEquals("31,3,4,2,0,1", stored("r:com.example"));
    assertEquals("1,0,0,1,2,0", stored("r:com.example/id 7"));
    assertEquals("lamps=31 mode=3 time=4 speed=2 level=0 on=true", loaded("com.example"));
    assertEquals("lamps=1 mode=0 time=0 speed=1 level=2 on=false", loaded("com.example/id 7"));
  }

  @Test public void loadsWhatWasStored() {
    stored("r:@call", "0,0,0,0,0,0");
    assertEquals("instead of what it starts with", "lamps=0 mode=0 time=0 speed=0 level=0 on=false",
      loaded("@call"));
    stored("r:a", "3,1,2,0,2");
    assertEquals("five fields, from before there was an off", "lamps=3 mode=1 time=2 speed=0 level=2 on=true",
      loaded("a"));
    stored("r:a", "3,1,2,0,2,true");
    assertEquals("only 1 is on", "lamps=3 mode=1 time=2 speed=0 level=2 on=false", loaded("a"));
    stored("r:a", "3,1,2,0,2,1,9,x");
    assertEquals("more fields do no harm", "lamps=3 mode=1 time=2 speed=0 level=2 on=true", loaded("a"));
    stored("r:a", "99,-1,7,8,9,1");
    assertEquals("the range is not looked at", "lamps=99 mode=-1 time=7 speed=8 level=9 on=true", loaded("a"));
  }

  /** Nothing guards against it: only the app itself writes here. */
  @Test public void throwsOnStoredDataItCannotRead() {
    for (String bad : new String[]{"", "x,1,1,1,1,1", "1, 1,1,1,1,1", "99999999999,1,1,1,1,1"}) {
      stored("r:a", bad);
      assertThrows(bad, NumberFormatException.class, () -> load("a"));
    }
    for (String bad : new String[]{"1", "1,1,1,1", "1,1,1,1,", ","}) {
      stored("r:a", bad);
      assertThrows(bad, ArrayIndexOutOfBoundsException.class, () -> load("a"));
    }
  }

  @Test public void playsWhenOnWithAnyLight() {
    assertTrue(rule(1, 0, 0, 0, 0, true).plays());
    assertTrue(rule(16, 0, 0, 0, 0, true).plays());
    assertFalse(rule(0, 0, 0, 0, 0, true).plays());
    assertFalse(rule(31, 0, 0, 0, 0, false).plays());
  }

  @Test public void knowsItsLights() {
    Rule r = rule(0b10010, 0, 0, 0, 0, true);
    assertFalse(r.has(0));
    assertTrue(r.has(1));
    assertFalse(r.has(2));
    assertFalse(r.has(3));
    assertTrue(r.has(4));
  }

  // ---- the list ----

  @Test public void remembersWhatIsOnTheList() {
    assertNull(listed("a"));
    rules().setListed("a", false);
    assertEquals(false, listed("a"));
    assertFalse(prefs().getBoolean("l:a", true));
    rules().setListed("a", true);
    assertEquals(true, listed("a"));
    assertNull(listed("b"));
  }

  @Test public void hasARuleOfItsOwn() {
    assertTrue(own("com.whatsapp"));
    assertTrue(own("@call"));
    assertFalse(own("com.example"));
    stored("r:com.example", "0,0,0,0,0,0");
    assertTrue(own("com.example"));
    assertFalse(own("com.example.two"));
  }

  // ---- people ----

  @Test public void keysOfPeople() {
    assertEquals("a.b/c", RuleKeys.person("a.b", "c"));
    assertTrue(RuleKeys.isPerson("a.b/c"));
    assertFalse(RuleKeys.isPerson("a.b"));
    assertFalse(RuleKeys.isPerson("/c"));
    assertEquals("a.b", RuleKeys.appOf("a.b/c/d"));
    assertEquals("a.b", RuleKeys.appOf("a.b"));
    assertEquals("/c", RuleKeys.appOf("/c"));
  }

  @Test public void listsPeopleByNameWithoutCase() {
    addPerson("a/3", "carl");
    addPerson("a/1", "Bea");
    addPerson("a/2", "anna");
    addPerson("a/x/y", "Dan");
    addPerson("ab/1", "Other");
    addPerson("b/a/1", "Other");
    stored("r:a/9", "1,1,1,1,1,1"); // a rule without a name
    assertEquals("a/2=anna a/1=Bea a/3=carl a/x/y=Dan", people("a"));
    assertEquals("", people("c"));
  }

  @Test public void removesAPersonWithTheirRule() {
    addPerson("a/1", "Ann");
    addPerson("a/2", "Bea");
    stored("r:a/1", "1,1,1,1,1,1");
    stored("r:a/2", "2,1,1,1,1,1");
    stored("r:a", "3,1,1,1,1,1");
    rules().removePerson("a/1");
    assertEquals("a/2=Bea", people("a"));
    assertNull(stored("r:a/1"));
    assertEquals("2,1,1,1,1,1", stored("r:a/2"));
    assertEquals("3,1,1,1,1,1", stored("r:a"));
  }

  @Test public void findsByIdAndTakesTheNewName() {
    addPerson("a/7", "+381 60");
    addPerson("a/8", "Ann");
    assertEquals("by id, though someone else has the name", "a/7", find("a", "7", "Ann"));
    assertEquals("Ann", stored("n:a/7"));
    assertEquals("a/7", find("a", "7", "Ann"));
    assertNull(find("a", "9", "Zoe"));
    assertNull("another app", find("b", "7", "Ann"));
  }

  @Test public void findsByNameOnlyWithoutAnId() {
    addPerson("a/7", "Ann");
    assertEquals("the message has no id", "a/7", find("a", null, "Ann"));
    assertNull("case matters", find("a", null, "ann"));
    assertNull("it has an id, and it is another", find("a", "8", "Ann"));
    addPerson("a/Bea", "Bea");
    assertEquals("chosen from the contacts, where there is no id", "a/Bea", find("a", "8", "Bea"));
    assertEquals("Bea", stored("n:a/Bea"));
    addPerson("a/x", "Ann");
    assertNotNull(find("a", null, "Ann"));
  }

  @Test public void anIdGoesBeforeAName() {
    addPerson("a/Ann", "Ann");
    addPerson("a/7", "Zed");
    assertEquals("a/7", find("a", "7", "Ann"));
  }

  // ---- words ----

  @Test public void saysHowLong() {
    assertEquals("5 s", time(0, "a"));
    assertEquals("15 s", time(1, "@call"));
    assertEquals("30 s", time(2, "a"));
    assertEquals("60 s", time(3, "@low"));
    assertEquals("Until read", time(4, "a"));
    assertEquals("Until read", time(4, "@sms"));
    assertEquals("Until read", time(4, "@missed"));
    assertEquals("While ringing", time(4, "@call"));
    assertEquals("While ringing", time(4, "@call/Ann"));
    assertEquals("All the time", time(4, "@charge"));
    assertEquals("All the time", time(4, "@full"));
    assertEquals("10 min", time(4, "@low"));
  }

  @Test public void sumsUp() {
    assertEquals("Steady, 5 s", RuleLabels.summary(rule(1, 0, 0, 0, 0, true), "a"));
    assertEquals("Blink, 15 s", RuleLabels.summary(rule(1, 1, 1, 0, 0, true), "a"));
    assertEquals("Fade, until read", RuleLabels.summary(rule(1, 2, 4, 0, 0, true), "a/Ann"));
    assertEquals("Chase, while ringing", RuleLabels.summary(rule(1, 3, 4, 0, 0, true), "@call/Ann"));
    assertEquals("Steady, all the time", RuleLabels.summary(rule(1, 0, 4, 0, 0, true), "@full"));
    assertEquals("No lights", RuleLabels.summary(rule(0, 1, 1, 0, 0, true), "a"));
    assertEquals("Off", RuleLabels.summary(rule(1, 1, 1, 0, 0, false), "a"));
    assertEquals("Off", RuleLabels.summary(rule(0, 1, 1, 0, 0, false), "a"));
  }

  // ---- how it moves ----

  private static void glows(float expected, Rule r, int lamp, long t) {
    assertEquals("light " + lamp + " at " + t, expected, r.glow(lamp, t), 1e-6f);
  }

  @Test public void lightsThatAreNotChosenStayDark() {
    for (int mode = 0; mode < 4; mode++)
      for (long t : new long[]{0, 500, 750}) glows(0, moving(0b10110, mode, 1), 0, t);
  }

  @Test public void steady() { for (long t : new long[]{0, 1, 500, 1_000_000}) glows(1, moving(2, 0, 1), 1, t); }

  @Test public void blinksHalfOnHalfOff() {
    int[] half = {900, 500, 220};
    for (int speed = 0; speed < 3; speed++) {
      Rule r = moving(0b11, 1, speed);
      int p = half[speed];
      for (int lamp = 0; lamp < 2; lamp++) {
        glows(1, r, lamp, 0);
        glows(1, r, lamp, p - 1);
        glows(0, r, lamp, p);
        glows(0, r, lamp, 2 * p - 1);
        glows(1, r, lamp, 2 * p);
      }
    }
  }

  @Test public void fadesFromDarkToBrightAndBack() {
    int[] half = {900, 500, 220};
    for (int speed = 0; speed < 3; speed++) {
      Rule r = moving(1, 2, speed);
      int p = half[speed];
      glows(0, r, 0, 0);
      glows(.5f, r, 0, p / 2);
      glows(1, r, 0, p);
      glows(.5f, r, 0, p * 3 / 2);
      glows(0, r, 0, 2 * p);
    }
    glows(.14644661f, moving(1, 2, 1), 0, 125);
  }

  @Test public void chasesThroughTheChosenLights() {
    int[] step = {900, 500, 220};
    for (int speed = 0; speed < 3; speed++) {
      Rule r = moving(0b10110, 3, speed); // 1, 2 and 4
      int[] order = {1, 2, 4, 1};
      for (int i = 0; i < order.length; i++) {
        for (int lamp = 0; lamp < 5; lamp++) {
          glows(lamp == order[i] ? 1 : 0, r, lamp, i * step[speed]);
          glows(lamp == order[i] ? 1 : 0, r, lamp, (i + 1) * step[speed] - 1);
        }
      }
    }
    for (long t : new long[]{0, 500, 1000}) glows(1, moving(4, 3, 1), 2, t); // one light has nowhere to go
  }

  // ---- quiet hours ----

  @Test public void quietHoursForTheFrontScreen() {
    assertEquals("23-7", quietHours());
    quiet(true, 0, 23);
    assertEquals("0-23", quietHours());
    quiet(true, 5, 5);
    assertEquals("", quietHours());
    quiet(false, 23, 7);
    assertEquals("", quietHours());
  }

  private static final long MINUTE = 60000, HOUR = 60 * MINUTE;

  @Test public void quietOverMidnight() {
    assertEquals(MINUTE, untilQuiet(23, 7, 22, 59));
    assertEquals(0, untilQuiet(23, 7, 23, 0));
    assertEquals(0, untilQuiet(23, 7, 0, 0));
    assertEquals(0, untilQuiet(23, 7, 6, 59));
    assertEquals(16 * HOUR, untilQuiet(23, 7, 7, 0));
  }

  @Test public void quietWithinADay() {
    assertEquals(MINUTE, untilQuiet(13, 15, 12, 59));
    assertEquals(0, untilQuiet(13, 15, 13, 0));
    assertEquals(0, untilQuiet(13, 15, 14, 59));
    assertEquals(22 * HOUR, untilQuiet(13, 15, 15, 0));
    assertEquals(13 * HOUR + MINUTE, untilQuiet(13, 15, 23, 59));
    assertEquals(0, untilQuiet(0, 1, 0, 0));
    assertEquals(23 * HOUR, untilQuiet(0, 1, 1, 0));
  }

  @Test public void theSameHourTwiceIsNeverQuiet() {
    for (int hour : new int[]{0, 7, 8}) assertEquals(-1, untilQuiet(7, 7, hour, 0));
  }

  @Test public void looksAtTheClockInWholeMinutes() {
    clock.set(22, 58); // and 30 seconds, which are not counted
    assertEquals(2 * MINUTE, untilQuiet());
    clock.set(23, 0);
    assertEquals(0, untilQuiet());
    clock.set(7, 0);
    assertEquals(16 * HOUR, untilQuiet());
    quiet(true, 9, 10);
    assertEquals(2 * HOUR, untilQuiet());
    quiet(true, 7, 7);
    assertEquals(-1, untilQuiet());
    quiet(false, 7, 8);
    assertEquals(-1, untilQuiet());
  }
}
