package app.callback.lights.helper;

import android.content.Context;
import android.os.FileObserver;
import java.io.File;
import java.util.Map;

/** The inside of what listens to the helper, for tests in other packages. */
public final class HelperAccess {
  /** As in a new process, with this folder for the battery. */
  public static void reset(File battery) {
    Battery.folder = battery;
    HelperEvents.replace(null);
  }

  /** No longer listens. */
  public static void stop(Context context) {
    if (watcher(context) != null) watcher(context).stopWatching();
  }

  /** Null until it has started. */
  public static FileObserver watcher(Context context) {
    return HelperEvents.get(context).watcher;
  }

  public static boolean isPluggedIn(Context context) { return HelperEvents.get(context).pluggedIn; }

  /** What the helper counted, by the names it uses. */
  public static Map<String, Integer> batteryStats(Context context) {
    return BatteryStats.parse(new BatteryMonitor(new HelperFiles(context)).report());
  }

  /** "on", "off", or empty when never touched. */
  public static String chosenWifi(Context context) {
    return new Tweaks(new HelperFiles(context)).chosenWifi();
  }

  /** Seconds in words. */
  public static String duration(int seconds) { return BatteryStats.duration(seconds); }
}
