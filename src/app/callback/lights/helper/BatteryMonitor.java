package app.callback.lights.helper;

import android.os.SystemClock;

/** Gets the {@link BatteryStats} from the helper, which only counts them anew when it is asked. */
public final class BatteryMonitor {
  private static final long REQUEST_MILLIS = 5000;

  private final HelperFiles files;
  private long lastRequest;

  public BatteryMonitor(HelperFiles files) { this.files = files; }

  /** Asks for fresh numbers. Can be called as often as the page is drawn: it asks only now and then. */
  public void requestStats() {
    long now = SystemClock.elapsedRealtime();
    if (now - lastRequest < REQUEST_MILLIS) return;
    lastRequest = now;
    files.choose(HelperFiles.BATTERY_STATS_REQUEST, now + "\n");
  }

  public BatteryStats stats() { return new BatteryStats(report()); }

  String report() { return files.reported(HelperFiles.BATTERY_STATS); }
}
