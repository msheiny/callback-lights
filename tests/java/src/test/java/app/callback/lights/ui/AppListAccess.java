package app.callback.lights.ui;

import android.content.pm.PackageManager;

/** The inside of the list of apps, for tests in other packages. */
public final class AppListAccess {
  public static boolean canNotify(PackageManager packages, String app) { return AppList.canNotify(packages, app); }
}
