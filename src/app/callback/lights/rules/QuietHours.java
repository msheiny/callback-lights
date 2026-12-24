package app.callback.lights.rules;

import android.content.Context;
import android.content.SharedPreferences;
import app.callback.lights.front.FrontSettings;
import java.util.Calendar;

/**
 * The hours in which nothing lights up, from one full hour to another. Stored next to the rules. Changes call
 * FrontSettings.refresh, as the file of the front screen has these hours too.
 */
public final class QuietHours {
  /** Instead of a time until quiet hours: they never begin. */
  public static final long NEVER = -1;

  private static final String ON = "quiet";
  private static final String FROM = "from";
  private static final String TO = "to";
  private static final int DEFAULT_FROM = 23;
  private static final int DEFAULT_TO = 7;

  private static final int MINUTES_PER_DAY = 24 * 60;
  private static final long MILLIS_PER_MINUTE = 60_000;

  private final Context context;
  private final SharedPreferences preferences;

  public QuietHours(Context context) {
    this.context = context;
    preferences = RuleStore.preferences(context);
  }

  public boolean isOn() { return preferences.getBoolean(ON, true); }

  public int fromHour() { return preferences.getInt(FROM, DEFAULT_FROM); }

  public int toHour() { return preferences.getInt(TO, DEFAULT_TO); }

  public void setOn(boolean on) { save(preferences.edit().putBoolean(ON, on)); }

  public void setFromHour(int hour) { save(preferences.edit().putInt(FROM, hour)); }

  public void setToHour(int hour) { save(preferences.edit().putInt(TO, hour)); }

  private void save(SharedPreferences.Editor change) {
    change.apply();
    FrontSettings.refresh(context);
  }

  /** As the front screen takes them, such as "23-7"; empty when off. */
  public String format() {
    int from = fromHour();
    int to = toHour();
    return !isOn() || from == to ? "" : from + "-" + to;
  }

  /** Milliseconds until quiet hours begin; 0 while they last, or NEVER. */
  public long millisUntilStart() {
    if (!isOn()) return NEVER;
    Calendar now = Calendar.getInstance();
    int minuteOfDay = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
    return millisUntilStart(fromHour(), toHour(), minuteOfDay);
  }

  /** The same for given hours and a given minute of the day. The same hour twice is never quiet. */
  static long millisUntilStart(int fromHour, int toHour, int now) {
    int from = fromHour * 60;
    int to = toHour * 60;
    if (from == to) return NEVER;
    boolean overMidnight = from > to;
    boolean quiet = overMidnight ? now >= from || now < to : now >= from && now < to;
    if (quiet) return 0;
    return (from - now + MINUTES_PER_DAY) % MINUTES_PER_DAY * MILLIS_PER_MINUTE;
  }
}
