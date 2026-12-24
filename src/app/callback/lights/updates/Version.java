package app.callback.lights.updates;

import android.content.Context;
import android.content.pm.PackageManager;

/** Version numbers, such as 2.0.8. */
final class Version {
  private static final String LINK_TO_RELEASE = ".*/tag/v?[0-9]+(\\.[0-9]+)*";

  private Version() { }

  /** The version of this app. */
  static String installed(Context context) {
    try {
      return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
    } catch (PackageManager.NameNotFoundException e) {
      return "";
    }
  }

  /** Whether a is a later version than b. Parts that are missing count as 0; an unknown (empty) a is not newer. */
  static boolean isNewer(String a, String b) {
    if (a.isEmpty()) return false;
    String[] partsA = a.split("\\.");
    String[] partsB = b.split("\\.");
    for (int i = 0; i < Math.max(partsA.length, partsB.length); i++) {
      int partA = i < partsA.length ? number(partsA[i]) : 0;
      int partB = i < partsB.length ? number(partsB[i]) : 0;
      if (partA != partB) return partA > partB;
    }
    return false;
  }

  /** 0 for what is no number. */
  static int number(String text) {
    try {
      return Integer.parseInt(text.trim());
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /** The version at the end of a link to a release; null if it is no such link. */
  static String fromLink(String link) {
    if (link == null || !link.matches(LINK_TO_RELEASE)) return null;
    return link.substring(link.lastIndexOf('/') + 1).replaceFirst("^v", "");
  }
}
