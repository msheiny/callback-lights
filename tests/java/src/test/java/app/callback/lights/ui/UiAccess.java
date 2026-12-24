package app.callback.lights.ui;

import android.content.pm.PackageManager;

/** The inside of ui, for tests in other packages. */
public final class UiAccess {
  public static boolean canNotify(PackageManager packages, String app) { return AppList.canNotify(packages, app); }
  public static int selected(Page page) { return page.selected; }
  public static void select(Page page, int row) { page.selected = row; }
}
