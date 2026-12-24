package app.callback.lights.helper;

import java.io.File;
import java.util.Locale;

/** What the phone itself says about its battery at this moment. */
public final class Battery {
  // Values of status.
  public static final String CHARGING = "Charging";
  public static final String FULL = "Full";

  /** Instead of a temperature, when the phone does not say. */
  public static final int UNKNOWN_TEMPERATURE = -99;

  /** Not final, so that tests can use a folder of their own. */
  static File folder = new File("/sys/class/power_supply/battery");

  private Battery() { }

  /** In percent, as the phone writes it. */
  public static String capacity() { return read("capacity"); }

  public static String status() { return read("status"); }

  /** The current in or out of the battery; 0 when the phone does not say. */
  public static int milliamps() {
    try {
      return Math.abs(Integer.parseInt(read("current_now"))) / 1000;
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /** How fast it charges: in watts, or in mA when the voltage is not known. */
  public static String chargingSpeed() {
    int milliamps = milliamps();
    try {
      float volts = Integer.parseInt(read("voltage_now")) / 1e6f;
      return String.format(Locale.US, "%.1f W", milliamps * volts / 1000);
    } catch (NumberFormatException e) {
      return milliamps + " mA";
    }
  }

  /** In °C, or UNKNOWN_TEMPERATURE. */
  public static int temperature() {
    try {
      return Math.round(Integer.parseInt(read("temp")) / 10f);
    } catch (NumberFormatException e) {
      return UNKNOWN_TEMPERATURE;
    }
  }

  private static String read(String name) { return HelperFiles.firstLine(new File(folder, name)); }
}
