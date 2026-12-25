package app.callback.lights;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Where the phone has its battery. Runs without Robolectric: the class Events is then not the one that the other
 * tests have given a folder of their own.
 */
public class BatteryFolderTest {
  @Test public void isTheOneOfThePhone() {
    assertEquals("/sys/class/power_supply/battery", Events.batteryDir.getPath());
  }
}
