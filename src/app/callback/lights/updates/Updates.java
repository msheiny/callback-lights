package app.callback.lights.updates;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import app.callback.lights.helper.HelperFiles;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Whether there is a newer Lights. Off unless the user turns it on, and then only a look at GitHub when Lights
 * is opened. Also knows, without internet, when the app and the helper do not belong together.
 */
public final class Updates {
  private static final String LATEST_RELEASE = "https://github.com/hozemigel/callback-lights/releases/latest";
  public static final String HELPER_LINK = LATEST_RELEASE + "/download/lights-helper.rpm";
  private static final String APP_LINK = LATEST_RELEASE + "/download/lights.apk";

  private static final int TIMEOUT_MILLIS = 15_000;
  private static final long DAY_MILLIS = 24 * 3600 * 1000L;
  /** A check shows for at least this long, or "Up to date" would just flash up. */
  private static final long SHOWN_MILLIS = 1200;

  // The preferences "updates".
  private static final String ON = "on";
  /** When GitHub last answered. */
  private static final String CHECKED = "checked";
  /** The newest version, as far as GitHub said. */
  private static final String LATEST = "latest";
  /** The last check got no answer. */
  private static final String FAILED = "failed";

  private final Context context;
  private final HelperFiles files;
  private final SharedPreferences preferences;
  private final Runnable onChecked;

  /** Cleared by the thread that asks GitHub, read by the main thread. */
  volatile boolean checking;
  long checkStart;

  /** onChecked runs after each check, on the thread that asked GitHub. */
  public Updates(Context context, HelperFiles files, Runnable onChecked) {
    this.context = context;
    this.files = files;
    this.onChecked = onChecked;
    preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE);
  }

  // ---- asking GitHub ----

  public boolean isOn() { return preferences.getBoolean(ON, false); }

  public void setOn(boolean on) {
    preferences.edit().putBoolean(ON, on).apply();
    if (on) checkNow();
  }

  /** Checks if GitHub has not answered within a day. */
  public void checkDaily() {
    if (System.currentTimeMillis() - preferences.getLong(CHECKED, 0) >= DAY_MILLIS) checkNow();
  }

  /** Asks GitHub which release is the newest, on a thread of its own. Nothing else is sent. */
  public void checkNow() {
    if (!isOn() || checking) return;
    checking = true;
    checkStart = SystemClock.uptimeMillis();
    new Thread(() -> {
      save(askGitHub());
      checking = false;
      onChecked.run();
    }).start();
  }

  /**
   * The newest version, or null without an answer. The latest release sends the browser on to its tag, such as
   * .../tag/v1.9.3: that is all we need.
   */
  private static String askGitHub() {
    try {
      HttpURLConnection connection = (HttpURLConnection) new URL(LATEST_RELEASE).openConnection();
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("HEAD");
      connection.setConnectTimeout(TIMEOUT_MILLIS);
      connection.setReadTimeout(TIMEOUT_MILLIS);
      String link = connection.getHeaderField("Location");
      connection.disconnect();
      return Version.fromLink(link);
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  private void save(String version) {
    SharedPreferences.Editor change = preferences.edit().putBoolean(FAILED, version == null);
    if (version != null) change.putString(LATEST, version).putLong(CHECKED, System.currentTimeMillis());
    change.apply();
  }

  /** Whether to show that a check is going on. */
  public boolean isBusy() { return checking || SystemClock.uptimeMillis() - checkStart < SHOWN_MILLIS; }

  /** Whether GitHub has ever answered. */
  public boolean isLatestKnown() { return !latest().isEmpty(); }

  public boolean hasFailed() { return preferences.getBoolean(FAILED, false); }

  private String latest() { return preferences.getString(LATEST, ""); }

  // ---- comparing versions ----

  public String appVersion() { return Version.installed(context); }

  /** Whether the helper is from before this app: someone updated only the app. */
  public boolean isHelperBehindApp() {
    return files.isHelperInstalled() && Version.isNewer(appVersion(), files.helperVersion());
  }

  private boolean isAppOutdated() { return isOn() && Version.isNewer(latest(), appVersion()); }

  private boolean isHelperOutdated() {
    return isOn() && files.isHelperInstalled() && Version.isNewer(latest(), files.helperVersion());
  }

  /** What there is to download; empty when all is up to date. The helper carries the app of the same version. */
  public List<Download> downloads() {
    List<Download> downloads = new ArrayList<>();
    String title = "Lights " + latest() + " is out";
    if (isHelperOutdated()) {
      downloads.add(new Download(title, HELPER_LINK, "Press OK to download app and helper"));
    } else if (isAppOutdated()) {
      downloads.add(new Download(title, APP_LINK, "Press OK to download"));
    }
    if (!downloads.isEmpty()) {
      downloads.add(new Download("Separate files", LATEST_RELEASE, "Not recommended. Opens GitHub"));
    }
    return downloads;
  }

  /** How things stand, in one line. */
  public String summary() {
    if (!isOn()) return "Off. GitHub is not asked";
    if (isBusy()) return "Checking...";
    List<Download> downloads = downloads();
    if (!downloads.isEmpty()) return downloads.get(0).title;
    if (isLatestKnown()) return "Up to date";
    return hasFailed() ? "Could not check" : "On";
  }
}
