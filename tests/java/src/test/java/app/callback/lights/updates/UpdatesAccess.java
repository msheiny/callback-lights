package app.callback.lights.updates;

import android.os.SystemClock;

/** The inside of the updates, for tests in other packages. */
public final class UpdatesAccess {
  public static boolean isNewer(String a, String b) { return Version.isNewer(a, b); }
  public static int number(String text) { return Version.number(text); }
  public static String fromLink(String link) { return Version.fromLink(link); }
  public static boolean isChecking(Updates updates) { return updates.checking; }

  /** As if a check began at this moment. */
  public static void startCheck(Updates updates) {
    updates.checkStart = SystemClock.uptimeMillis();
  }
}
