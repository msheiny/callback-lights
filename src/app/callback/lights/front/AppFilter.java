package app.callback.lights.front;

import android.content.Context;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleStore;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

/** The apps the front screen shows when "My apps" is chosen. */
final class AppFilter {
  private static final String NONE = "none";

  private AppFilter() { }

  /**
   * Apps with lights on, for everyone or for one person, with a space between them; NONE without any.
   * Of the phone's own events only SMS and missed calls are here; calls always show.
   */
  static String appsWithLights(Context context) {
    RuleStore rules = new RuleStore(context);
    Set<String> keys = rules.savedKeys();
    // These have lights without a saved rule too.
    keys.addAll(Arrays.asList(RuleKeys.WHATSAPP, RuleKeys.MISSED_CALL, RuleKeys.SMS));
    Set<String> apps = new TreeSet<>();
    for (String key : keys) {
      String app = RuleKeys.appOf(key);
      if (isShown(app) && !rules.isRemoved(app) && rules.load(key).plays()) apps.add(app);
    }
    return apps.isEmpty() ? NONE : String.join(" ", apps);
  }

  private static boolean isShown(String app) {
    return !RuleKeys.isEvent(app) || app.equals(RuleKeys.MISSED_CALL) || app.equals(RuleKeys.SMS);
  }
}
