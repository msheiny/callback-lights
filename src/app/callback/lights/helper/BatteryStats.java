package app.callback.lights.helper;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** What the helper has counted since the phone was unplugged: "name=number" with spaces between them. */
public final class BatteryStats {
  /** Before this many seconds the numbers say little. */
  private static final int ENOUGH_SECONDS = 600;
  /** How long a full battery lasts can only be told after an hour and 2 % used. */
  private static final int ESTIMATE_SECONDS = 3600;
  private static final int ESTIMATE_PERCENT = 2;
  private static final float SECONDS_PER_HOUR = 3600;

  /** What can wake the phone, as the helper calls it, and the words for it in the same order. */
  private static final String[] WAKE_REASONS = {"wifi", "mobile", "battery", "alarm", "other"};
  private static final String[] WAKE_WORDS =
    {"Wi-Fi", "Mobile network", "Battery check", "Alarms", "Other things"};

  private final Map<String, Integer> counts;

  BatteryStats(String report) { counts = parse(report); }

  /** Leaves out what is no number. */
  static Map<String, Integer> parse(String report) {
    Map<String, Integer> counts = new HashMap<>();
    for (String entry : report.split(" ")) {
      int equals = entry.indexOf('=');
      if (equals <= 0) continue;
      try {
        counts.put(entry.substring(0, equals), Integer.parseInt(entry.substring(equals + 1)));
      } catch (NumberFormatException e) {
        // From a helper that counts something else.
      }
    }
    return counts;
  }

  private int count(String name) { return counts.getOrDefault(name, 0); }

  private int secondsUnplugged() { return count("since"); }

  /** Such as "3 h 5 min". */
  public String timeUnplugged() { return duration(secondsUnplugged()); }

  static String duration(int seconds) {
    int hours = seconds / 3600;
    int minutes = seconds / 60 % 60;
    return hours > 0 ? hours + " h " + minutes + " min" : minutes + " min";
  }

  /** Whether there is enough to show. */
  public boolean isEnough() { return secondsUnplugged() >= ENOUGH_SECONDS; }

  public int percentUsed() { return Math.max(0, count("used")); }

  public int percentAsleep() {
    return Math.max(0, 100 - Math.round(count("awake") * 100f / secondsUnplugged()));
  }

  /** Real ones: each sleep ends in one. */
  public int wakeUpsPerHour() { return Math.round(count("sleeps") * SECONDS_PER_HOUR / secondsUnplugged()); }

  /** How long a full battery would last at this rate, in words. */
  public String fullBatteryLasts() {
    if (percentUsed() < ESTIMATE_PERCENT || secondsUnplugged() < ESTIMATE_SECONDS) return "Not known yet";
    float hours = 100 / (percentUsed() * SECONDS_PER_HOUR / secondsUnplugged());
    return hours >= 48 ? String.format(Locale.US, "%.1f days", hours / 24) : Math.round(hours) + " hours";
  }

  /** What woke the phone most often, in words. */
  public String mainWakeReason() {
    int total = 0;
    int main = 0;
    for (int i = 0; i < WAKE_REASONS.length; i++) {
      total += count(WAKE_REASONS[i]);
      if (count(WAKE_REASONS[i]) > count(WAKE_REASONS[main])) main = i;
    }
    return total > 0 ? WAKE_WORDS[main] : "–";
  }
}
