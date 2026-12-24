package app.callback.lights.front;

import android.content.Context;
import app.callback.lights.helper.HelperFiles;

/**
 * What the helper made of the front screen. It says "on", "off", "failed" or "old", and the id of the settings
 * it is talking about.
 */
public final class FrontStatus {
  private final Context context;
  private final HelperFiles files;

  public FrontStatus(Context context) {
    this.context = context;
    files = new HelperFiles(context);
  }

  String report() { return files.reported(HelperFiles.DONE_FRONT); }

  /** Whether there is a helper that knows the front screen. One before 2.0 says nothing about it. */
  public boolean isSupported() { return files.isHelperInstalled() && !report().isEmpty(); }

  /** Whether the helper has yet to do what was saved last. */
  public boolean isWaiting(FrontSettings settings) {
    return FrontSettings.file(context).exists() && !report().endsWith(" " + settings.id);
  }

  /** Whether it was turned on here but does not show: the page did not come up, or the system is too old. */
  public boolean isGivenUp(FrontSettings settings) {
    return report().equals("failed " + settings.id) || needsNewerSystem(settings);
  }

  /** Whether the phone's Sailfish OS is from before it could show such a page. */
  public boolean needsNewerSystem(FrontSettings settings) { return report().equals("old " + settings.id); }
}
