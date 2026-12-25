package app.callback.lights.helper;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Where the phone has its battery. Runs without Robolectric: the class Battery is then not the one that the other
 * tests have given a folder of their own.
 */
public class BatteryFolderTest {
  @Test public void isTheOneOfThePhone() {
    assertEquals("/sys/class/power_supply/battery", Battery.folder.getPath());
  }
}
