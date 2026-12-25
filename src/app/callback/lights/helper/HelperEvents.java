package app.callback.lights.helper;

import android.content.Context;
import android.util.Log;
import app.callback.lights.people.ContactBook;
import app.callback.lights.player.Player;
import app.callback.lights.rules.Rule;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleStore;

/**
 * Calls, SMS and charging: turns what the helper reports into lights.
 *
 * <p>There is one for the app. Reports come on the thread of the {@link EventWatcher}, the rest on the main
 * thread, so every method that uses the state is synchronized.
 */
public final class HelperEvents {
  /** Guarded by the class. */
  private static HelperEvents instance;

  private final HelperFiles files;
  private final RuleStore rules;
  private final ContactBook contacts;
  private final Player player;

  // Those that are not private are for the tests to look at.
  EventWatcher watcher;
  private boolean ringing;
  /** The number of the last call. Only in memory. */
  String caller = "";
  boolean pluggedIn;
  /** Stays true until unplugged, or 99 % would start charging all over. */
  private boolean full;
  /** The key of the charging rule that applies now; empty when unplugged. */
  private String chargingKey = "";

  public static synchronized HelperEvents get(Context context) {
    if (instance == null) instance = new HelperEvents(context.getApplicationContext());
    return instance;
  }

  /** Lets a test start over; null for a new one at the next call of get. */
  static synchronized void replace(HelperEvents events) { instance = events; }

  HelperEvents(Context context) {
    files = new HelperFiles(context);
    rules = new RuleStore(context);
    contacts = new ContactBook(context);
    player = Player.get(context);
  }

  /** Starts listening to the helper. Does nothing if that has been done. */
  public synchronized void start() {
    if (watcher != null) return;
    files.makeReportsFolder();
    watcher = new EventWatcher(files, this::handle);
    watcher.start();
    String status = Battery.status();
    boolean charging = status.equals(Battery.CHARGING);
    full = status.equals(Battery.FULL) || charging && Battery.capacity().equals("100");
    pluggedIn = full || charging;
    showCharging(false);
  }

  /** A rule was changed: charging may be lit right now, and follows. */
  public synchronized void ruleChanged(String key) {
    if (key.equals(RuleKeys.CHARGING) || key.equals(RuleKeys.BATTERY_FULL)) showCharging(false);
  }

  /** Reacts to a report: the name of its file and its first line. */
  synchronized void handle(String name, String value) {
    Log.i("Lights", "event " + name + (HelperFiles.isPhoneNumber(name) ? "" : " " + value));
    switch (name) {
      case HelperFiles.CALL:
        callChanged(value);
        break;
      case HelperFiles.CALLER:
        // Mostly comes before the ringing; if not, the lights change to those of this person.
        caller = value;
        if (ringing) playPerson(RuleKeys.CALL, value);
        break;
      case HelperFiles.SENDER:
        playPerson(RuleKeys.SMS, value);
        break;
      case HelperFiles.MISSED_CALL:
        if (value.equals("on")) play(RuleKeys.MISSED_CALL, caller);
        else player.stop(RuleKeys.MISSED_CALL);
        break;
      case HelperFiles.SMS:
        play(RuleKeys.SMS, "");
        break;
      case HelperFiles.LOCK:
        if (value.equals("unlocked")) player.markRead(RuleKeys.SMS);
        break;
      case HelperFiles.CHARGER:
        chargerChanged(value.equals("on"));
        break;
      case HelperFiles.BATTERY:
        batteryChanged(value);
        break;
      default: // the answer to a choice made in the app, which the pages read themselves
    }
  }

  // ---- calls and SMS ----

  private void callChanged(String state) {
    boolean wasRinging = ringing;
    ringing = state.equals("ringing");
    if (ringing) {
      play(RuleKeys.CALL, caller);
      return;
    }
    player.stop(RuleKeys.CALL);
    // An older missed call was still unseen when this one rang: its lights come back.
    if (wasRinging && state.equals("none") && hasUnseenMissedCall()) play(RuleKeys.MISSED_CALL, caller);
  }

  private boolean hasUnseenMissedCall() { return files.reported(HelperFiles.MISSED_CALL).equals("on"); }

  /** Plays the rule of whoever has this number, or else the one for everybody. */
  private void play(String event, String number) {
    if (rules.isRemoved(event)) return;
    String person = contacts.ruleForNumber(event, number);
    player.play(rules.load(person != null ? person : event), event);
  }

  /** The rule for everybody may be playing already, and now we know whose number it is. */
  private void playPerson(String event, String number) {
    if (contacts.ruleForNumber(event, number) == null) return;
    player.stop(event); // the person's own rule may be off
    play(event, number);
  }

  // ---- battery ----

  private void chargerChanged(boolean nowPluggedIn) {
    pluggedIn = nowPluggedIn;
    if (pluggedIn) player.stop(RuleKeys.LOW_BATTERY);
    else full = false;
    showCharging(true);
  }

  private void batteryChanged(String level) {
    if (pluggedIn && level.equals("full")) {
      full = true;
      showCharging(true);
    }
    boolean low = level.equals("low") || level.equals("empty");
    if (!pluggedIn && low) play(RuleKeys.LOW_BATTERY, "");
  }

  /**
   * Lets the lights show whether the phone charges or is full.
   *
   * @param news whether that just changed. Only then a rule that lasts some seconds plays
   */
  private void showCharging(boolean news) {
    String key = !pluggedIn ? "" : full ? RuleKeys.BATTERY_FULL : RuleKeys.CHARGING;
    if (news && key.equals(chargingKey)) return;
    chargingKey = key;
    player.stop(RuleKeys.CHARGING);
    player.stop(RuleKeys.BATTERY_FULL);
    Rule rule = key.isEmpty() || rules.isRemoved(key) ? null : rules.load(key);
    boolean stays = rule != null && rule.plays() && rule.lastsUntilRead();
    player.setAmbient(stays ? rule : null);
    if (rule != null && !stays && news) player.play(rule, key);
  }
}
