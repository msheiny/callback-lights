package app.callback.lights;

import java.util.SimpleTimeZone;
import java.util.TimeZone;
import org.junit.rules.ExternalResource;

/**
 * Chooses the time of day the app sees, whatever the real clock says, by moving the time zone.
 * It is set to half past the minute, so it stays in that minute for the length of a test.
 */
public class LocalTime extends ExternalResource {
  private static final long DAY = 24 * 3600 * 1000L;
  private final TimeZone before = TimeZone.getDefault();

  public void set(int hour, int minute) {
    long wanted = (hour * 60 + minute) * 60000L + 30000, utc = System.currentTimeMillis() % DAY;
    TimeZone.setDefault(new SimpleTimeZone((int) ((wanted - utc + DAY * 3 / 2) % DAY - DAY / 2), "test"));
  }

  @Override protected void after() { TimeZone.setDefault(before); }
}
