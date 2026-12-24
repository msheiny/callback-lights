package app.callback.lights.ui;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import app.callback.lights.helper.HelperFiles;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleOwner;
import app.callback.lights.rules.RuleStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the Notifications page lists: the events of the helper, then the apps, each with its people under it.
 * Also what is not on the list, for the page to add it from. Empty until {@link #load}.
 */
public final class AppList {
  /** The key of the last row, which leads to what is not on the list. */
  public static final String ADD_ROW = "+";
  /** The key of the first row while there is no helper. */
  public static final String HELPER_ROW = "!";

  private static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";
  /** From this Android version on an app has to ask before it can send notifications. */
  private static final int ANDROID_13 = 33;

  private final Context context;
  private final PackageManager packages;
  private final HelperFiles helper;
  private final RuleStore rules;

  private final List<RuleOwner> rows = new ArrayList<>();
  private final List<Candidate> unlisted = new ArrayList<>();
  private int openedRow;

  public AppList(Context context, HelperFiles helper, RuleStore rules) {
    this.context = context;
    packages = context.getPackageManager();
    this.helper = helper;
    this.rules = rules;
  }

  public List<RuleOwner> rows() { return rows; }

  public List<Candidate> unlisted() { return unlisted; }

  /** The row with this key, or the first one. */
  public int rowOf(String key) {
    int found = 0;
    for (int i = 0; i < rows.size(); i++) {
      if (rows.get(i).key.equals(key)) found = i;
    }
    return found;
  }

  /** Remembers which row has its page open. */
  public void setOpenedRow(int row) { openedRow = row; }

  public int openedRow() { return openedRow; }

  /** The app, event or person whose page is open, or was last. */
  public RuleOwner opened() { return rows.get(openedRow); }

  /** Puts everything together again from what is installed now. */
  public void load() {
    rows.clear();
    unlisted.clear();
    boolean hasHelper = helper.isHelperInstalled();
    List<RuleOwner> owners = new ArrayList<>();
    if (hasHelper) owners.addAll(sortEvents());
    owners.addAll(sortApps());
    unlisted.sort((a, b) -> a.name.compareToIgnoreCase(b.name));

    // Where calls and SMS will be once the helper is there, so that nobody has to scroll for it.
    if (!hasHelper) rows.add(new RuleOwner(HELPER_ROW, "Calls, SMS, charging"));
    for (RuleOwner owner : owners) {
      rows.add(owner);
      rows.addAll(rules.people(owner.key));
    }
    rows.add(new RuleOwner(ADD_ROW, "Add to list"));
  }

  /** Returns the events for the list; the others go to the unlisted. */
  private List<RuleOwner> sortEvents() {
    List<RuleOwner> listed = new ArrayList<>();
    for (RuleOwner event : RuleKeys.EVENTS) {
      if (rules.isRemoved(event.key)) unlisted.add(new Candidate(event.key, event.name, "Removed"));
      else listed.add(event);
    }
    return listed;
  }

  /** Returns the apps for the list, those with a rule first; the others go to the unlisted. */
  private List<RuleOwner> sortApps() {
    List<RuleOwner> listed = new ArrayList<>();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    Set<String> seen = new HashSet<>();
    for (ResolveInfo entry : packages.queryIntentActivities(launcher, 0)) {
      ApplicationInfo info = entry.activityInfo.applicationInfo;
      String app = entry.activityInfo.packageName;
      if (app.equals(context.getPackageName()) || !seen.add(app)) continue;
      String name = info.loadLabel(packages).toString();
      String reason = whyUnlisted(app, (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
      if (reason == null) listed.add(new RuleOwner(app, name));
      else unlisted.add(new Candidate(app, name, reason));
    }
    Comparator<RuleOwner> withRuleFirst = Comparator.comparing(app -> !rules.hasRule(app.key));
    listed.sort(withRuleFirst.thenComparing((a, b) -> a.name.compareToIgnoreCase(b.name)));
    return listed;
  }

  /** Null for an app that belongs on the list. What the user said about it goes first. */
  private String whyUnlisted(String app, boolean system) {
    Boolean chosen = rules.listed(app);
    if (chosen != null) return chosen ? null : "Removed";
    boolean notifies = rules.hasRule(app) || rules.hasNotified(app) || canNotify(packages, app);
    if (!notifies) return "No notifications";
    return system ? "System app" : null;
  }

  /** Whether an app may send notifications at all, going by its manifest. */
  static boolean canNotify(PackageManager packages, String app) {
    try {
      PackageInfo info = packages.getPackageInfo(app, PackageManager.GET_PERMISSIONS);
      if (info.applicationInfo.targetSdkVersion < ANDROID_13) return true;
      String[] permissions = info.requestedPermissions;
      return permissions != null && Arrays.asList(permissions).contains(POST_NOTIFICATIONS);
    } catch (PackageManager.NameNotFoundException e) {
      return true;
    }
  }
}
