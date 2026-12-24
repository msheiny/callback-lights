package app.callback.lights;

import android.content.Context;
import android.os.FileObserver;
import android.util.Log;
import java.io.*;

/** Calls, SMS and charging. The helper on the Sailfish side drops them here as small files. */
class Events {
  static final String CALL = "@call", MISSED = "@missed", SMS = "@sms", LOW = "@low", CHARGE = "@charge", FULL = "@full";
  static final String[][] ROWS = {{CALL, "Calls"}, {MISSED, "Missed call"}, {SMS, "SMS"}, {CHARGE, "Charging"}, {FULL, "Battery full"}, {LOW, "Battery low"}};
  /** What the phone says about its battery. Not final, so that tests can use a folder of their own. */
  static File batteryDir = new File("/sys/class/power_supply/battery");
  static FileObserver watch;
  static boolean plugged, full, ringing;
  static String shown = "";
  /** The number of the last call, only in memory. */
  static String caller = "";

  static File dir(Context c) { return new File(c.getFilesDir(), "events"); }

  static boolean helper(Context c) { return new File(dir(c), "helper").exists(); }

  static synchronized void start(Context c) {
    if (watch != null) return;
    File d = dir(c); d.mkdirs();
    watch = new FileObserver(d.getPath(), FileObserver.MOVED_TO) {
      @Override public void onEvent(int e, String name) { arrived(c, name); }
    };
    // Left from when nobody was listening.
    for (String n : new String[]{"caller", "sender"}) new File(d, n).delete();
    new File(c.getFilesDir(), "number").delete();
    watch.startWatching();
    String s = read(new File(batteryDir, "status"));
    full = s.equals("Full") || s.equals("Charging") && read(new File(batteryDir, "capacity")).equals("100");
    plugged = full || s.equals("Charging");
    battery(c, false);
  }

  /** The helper has put a file with this name in the folder. */
  static void arrived(Context c, String name) {
    if (name == null) return;
    File f = new File(dir(c), name);
    if (number(name)) {
      // Numbers do not stay behind. Moved away first: the next one may land here while this one is read.
      File mine = new File(c.getFilesDir(), "number");
      if (!f.renameTo(mine)) return; // already taken, with the event before this one
      f = mine;
    }
    String v = read(f);
    if (number(name)) f.delete();
    event(c, name, v);
  }

  static boolean number(String event) { return event.equals("caller") || event.equals("sender"); }

  static synchronized void event(Context c, String name, String v) {
    Log.i("Lights", "event " + name + (number(name) ? "" : " " + v));
    switch (name) {
      case "call":
        if (v.equals("ringing")) once(c, CALL, caller);
        else {
          Player.stop(CALL);
          // An older missed call was still unseen when this one rang: its light comes back.
          if (ringing && v.equals("none") && read(new File(dir(c), "missed")).equals("on")) once(c, MISSED, caller);
        }
        ringing = v.equals("ringing");
        break;
      // Normally comes before the ringing; if not, the light changes to that person's.
      case "caller": caller = v; if (ringing) person(c, CALL, v); break;
      case "sender": person(c, SMS, v); break;
      case "missed": if (v.equals("on")) once(c, MISSED, caller); else Player.stop(MISSED); break;
      case "sms": once(c, SMS, ""); break;
      case "lock": if (v.equals("unlocked")) Player.read(SMS); break;
      case "charger": plugged = v.equals("on"); if (plugged) Player.stop(LOW); else full = false; battery(c, true); break;
      // Stays "full" until unplugged, or 99 % would start it all over.
      case "battery":
        if (plugged && v.equals("full")) { full = true; battery(c, true); }
        if (!plugged && (v.equals("low") || v.equals("empty"))) once(c, LOW, "");
        break;
    }
  }

  static void once(Context c, String what, String number) {
    if (Boolean.FALSE.equals(Rule.listed(c, what))) return;
    String key = Contacts.rule(c, what, number);
    Player.play(c, Rule.load(c, key != null ? key : what), what);
  }

  /** It is already playing as anyone's; now we know whose it is. */
  static void person(Context c, String what, String number) {
    if (Contacts.rule(c, what, number) == null) return;
    Player.stop(what); // their own rule may be off
    once(c, what, number);
  }

  /** announce: also play a rule that only lasts some seconds. */
  static synchronized void battery(Context c, boolean announce) {
    String now = !plugged ? "" : full ? FULL : CHARGE;
    if (announce && now.equals(shown)) return;
    shown = now;
    Player.stop(CHARGE); Player.stop(FULL);
    Rule r = now.isEmpty() || Boolean.FALSE.equals(Rule.listed(c, now)) ? null : Rule.load(c, now);
    boolean stays = r != null && r.plays() && r.time == Rule.UNTIL_READ;
    Player.ambient(c, stays ? r : null);
    if (r != null && !stays && announce) Player.play(c, r, now);
  }

  static String read(File f) {
    try (BufferedReader b = new BufferedReader(new FileReader(f))) { String s = b.readLine(); return s == null ? "" : s.trim(); }
    catch (IOException e) { return ""; }
  }
}
