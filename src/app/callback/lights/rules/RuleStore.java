package app.callback.lights.rules;

import android.content.Context;
import android.content.SharedPreferences;
import app.callback.lights.front.FrontSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The preferences "lights": every rule, who has one, and what is on the list of notifications.
 * Has no state of its own, so any number of these can be used at once. Changes call FrontSettings.refresh, as
 * the front screen can show only the apps with lights on, and its file has a list of those.
 */
public final class RuleStore {
  private static final String PREFERENCES = "lights";
  // What a preference is about, in front of the key.
  private static final String RULE = "r:";
  private static final String LISTED = "l:";
  private static final String NAME = "n:";
  private static final String NOTIFIES = "s:";

  private final Context context;
  private final SharedPreferences preferences;

  public RuleStore(Context context) {
    this.context = context;
    preferences = preferences(context);
  }

  static SharedPreferences preferences(Context context) {
    return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
  }

  /** The stored rule, or the one it starts with. */
  public Rule load(String key) {
    String stored = preferences.getString(RULE + key, null);
    return stored == null ? Rule.defaultFor(key) : Rule.parse(stored);
  }

  public void save(String key, Rule rule) {
    preferences.edit().putString(RULE + key, rule.format()).apply();
    FrontSettings.refresh(context);
  }

  /** Whether it has a rule, stored or to start with. */
  public boolean hasRule(String key) {
    return key.equals(RuleKeys.WHATSAPP) || RuleKeys.isEvent(key) || preferences.contains(RULE + key);
  }

  /** The keys of all rules that were ever saved. */
  public Set<String> savedKeys() {
    Set<String> keys = new TreeSet<>();
    for (String name : preferences.getAll().keySet()) {
      if (name.startsWith(RULE)) keys.add(name.substring(RULE.length()));
    }
    return keys;
  }

  // ---- the list ----

  /** What the user said about it: true to show it on the list, false to remove it, null for nothing yet. */
  public Boolean listed(String key) {
    return preferences.contains(LISTED + key) ? (Boolean) preferences.getBoolean(LISTED + key, true) : null;
  }

  /** Whether the user took it off the list. */
  public boolean isRemoved(String key) { return Boolean.FALSE.equals(listed(key)); }

  public void setListed(String key, boolean listed) {
    preferences.edit().putBoolean(LISTED + key, listed).apply();
    FrontSettings.refresh(context);
  }

  /** Whether this app has sent a notification before. */
  public boolean hasNotified(String app) { return preferences.contains(NOTIFIES + app); }

  public void setNotified(String app) { preferences.edit().putBoolean(NOTIFIES + app, true).apply(); }

  // ---- people ----

  /** Everyone in this app who has a rule of their own, by name. */
  public List<RuleOwner> people(String app) {
    String prefix = NAME + RuleKeys.person(app, "");
    List<RuleOwner> people = new ArrayList<>();
    for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
      if (!entry.getKey().startsWith(prefix)) continue;
      people.add(new RuleOwner(entry.getKey().substring(NAME.length()), (String) entry.getValue()));
    }
    people.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
    return people;
  }

  public boolean hasPerson(String key) { return preferences.contains(NAME + key); }

  /** Adds a person, or gives them another name. */
  public void savePerson(String key, String name) { preferences.edit().putString(NAME + key, name).apply(); }

  public void removePerson(String key) {
    preferences.edit().remove(NAME + key).remove(RULE + key).apply();
    FrontSettings.refresh(context);
  }

  /**
   * The key of the rule for this chat, or null. Goes by the chat's id. The name only counts where the message
   * has no id (null), or where the person was picked from the contacts and has the name as id.
   */
  public String findPerson(String app, String id, String name) {
    String byName = null;
    for (RuleOwner person : people(app)) {
      String personId = person.key.substring(app.length() + 1);
      if (id != null && personId.equals(id)) {
        // Renamed, or a number that is now a contact.
        if (!person.name.equals(name)) savePerson(person.key, name);
        return person.key;
      }
      if (person.name.equals(name) && (id == null || personId.equals(name))) byName = person.key;
    }
    return byName;
  }
}
