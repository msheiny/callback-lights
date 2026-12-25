package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;
import org.robolectric.annotation.Config;

/** The Battery page. */
public class ScreenBatteryTest extends ScreenCase {
  private static final String BATTERY = "down down down ok";

  private void stats(String s) { phone.helper("battery-stats", s); }

  @Test public void withoutTheHelper() {
    phone.battery("temp", "254");
    open(BATTERY);
    golden("battery-no-helper");
  }

  @Test public void sinceUnplugged() {
    helper(VERSION);
    stats("since=36000 used=12 awake=3600 sleeps=250 wifi=3 mobile=90 battery=4 alarm=5 other=6 strange x=y");
    open(BATTERY);
    golden("battery-stats");
  }

  @Test public void charging() {
    helper(VERSION);
    battery("80", "Charging", "1500000");
    phone.battery("voltage_now", "4200000");
    phone.battery("temp", "451");
    stats("since=36000 used=12");
    open(BATTERY);
    golden("battery-charging");
    battery("100", "Full", "0");
    shows("100 % / Full / Battery 45 °C, hot / When you unplug the charger, this");
  }

  @Test public void tooEarly() {
    helper(VERSION);
    open(BATTERY);
    golden("battery-early");
    stats("since=599");
    shows("uses it will show here in 10 minutes.");
    stats("since=600");
    shows(
      "Time / 10 min / Battery used / 0 % / Full battery lasts / Not known yet"
        + " / Sleeping / 100 % of the time / Wake-ups / 0 an hour / Mostly from / –");
  }

  @Test public void theNumbers() {
    helper(VERSION);
    open(BATTERY);
    stats("since=3599 used=2");
    shows("Time / 59 min /");
    shows("Full battery lasts / Not known yet");
    stats("since=3600 used=1");
    shows("Time / 1 h 0 min /");
    shows("Full battery lasts / Not known yet");
    stats("since=3600 used=2");
    shows("Full battery lasts / 2.1 days");
    stats("since=3600 used=3");
    shows("Full battery lasts / 33 hours");
    stats("since=36000 used=21");
    shows("Full battery lasts / 48 hours");
    stats("since=36000 used=-4");
    shows("Battery used / 0 %");
    stats("since=1000 awake=2000");
    shows("Sleeping / 0 % of the time");
    stats("since=1000 awake=254 sleeps=10");
    shows("Sleeping / 75 % of the time / Wake-ups / 36 an hour");
    String[][] from = {{"wifi", "Wi-Fi"}, {"mobile", "Mobile network"}, {"battery", "Battery check"},
      {"alarm", "Alarms"}, {"other", "Other things"}};
    for (String[] f : from) {
      stats("since=1000 wifi=1 " + f[0] + "=2");
      shows("Mostly from / " + f[1]);
    }
    stats("since=1000 mobile=3 alarm=3");
    shows("Mostly from / Mobile network"); // the first of equals
  }

  @Test public void theTemperature() {
    open(BATTERY);
    hides("°C");
    String[][] temps = {{"444", "Battery 44 °C /"}, {"445", "Battery 45 °C, hot"}, {"-104", "Battery -10 °C /"}};
    for (String[] t : temps) {
      phone.battery("temp", t[0]);
      shows(t[1]);
    }
    phone.battery("temp", "-500");
    hides("°C");
    phone.battery("temp", "warm");
    hides("°C");
  }

  @Test public void staysLive() {
    open(BATTERY);
    assertEquals(2000, redrawnAfter());
  }

  /** The helper is asked for new numbers when the page is drawn, but not again within five seconds. */
  @Test public void asksTheHelper() {
    helper(VERSION);
    open("");
    assertFalse(phone.file("battery-ask").exists());
    press(BATTERY);
    String first = content(phone.file("battery-ask"));
    assertTrue(first, first.matches("\\d+\n"));
    after(4900);
    draw();
    assertEquals(first, content(phone.file("battery-ask")));
    after(150);
    draw();
    assertNotEquals(first, content(phone.file("battery-ask")));
  }

  @Test public void doesNotAskWithoutTheHelper() {
    open(BATTERY);
    assertFalse(phone.file("battery-ask").exists());
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    table(() -> {
      helper(VERSION);
      open(BATTERY);
    }).everyKey().taps(160, 200, 100, 420, 170, 420).golden("battery-keys");
    table(() -> open(BATTERY)).everyKey().keys("ok back").taps(160, 45, 160, 47, 160, 381, 100, 384, 170, 420)
      .golden("battery-keys-no-helper");
  }
}
