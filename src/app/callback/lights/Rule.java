package app.callback.lights;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** What the lights do for one app, and where that is stored. */
class Rule {
  static final String[] MODES = {"Steady", "Blink", "Fade", "Chase"};
  static final String[] TIMES = {"5 s", "15 s", "30 s", "60 s", "Until read"};
  static final String[] SPEEDS = {"Slow", "Normal", "Fast"};
  static final String[] LEVELS = {"Low", "Medium", "High"};
  static final int UNTIL_READ = 4;
  static final int[] SECONDS = {5, 15, 30, 60};

  /** Bit 0 is red, bit 4 is blue, in the order the lights sit on the phone. */
  int lamps, mode, time = 1, speed = 1, level = 1;
  /** Off keeps the settings but plays nothing. */
  boolean on = true;

  boolean plays() { return on && lamps != 0; }

  boolean has(int lamp) { return (lamps >> lamp & 1) == 1; }

  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("lights", 0); }

  static boolean own(Context c, String pkg) { return pkg.equals("com.whatsapp") || pkg.startsWith("@") || prefs(c).contains("r:" + pkg); }

  /** The user's own say on the list: true shown, false removed, null never said. */
  static Boolean listed(Context c, String pkg) {
    return prefs(c).contains("l:" + pkg) ? (Boolean) prefs(c).getBoolean("l:" + pkg, true) : null;
  }

  static void list(Context c, String pkg, boolean on) { prefs(c).edit().putBoolean("l:" + pkg, on).apply(); Front.changed(c); }

  // A person or group in one app has a rule of their own, under "package/chat". Package names have no slash.

  static String person(String pkg, String id) { return pkg + "/" + id; }

  static boolean isPerson(String key) { return key.indexOf('/') > 0; }

  static String app(String key) { return isPerson(key) ? key.substring(0, key.indexOf('/')) : key; }

  /** Everyone in this app with a rule of their own: key, name. */
  static List<String[]> people(Context c, String pkg) {
    List<String[]> l = new ArrayList<>();
    for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet())
      if (e.getKey().startsWith("n:" + pkg + "/")) l.add(new String[]{e.getKey().substring(2), (String) e.getValue()});
    l.sort((x, y) -> x[1].compareToIgnoreCase(y[1]));
    return l;
  }

  /** The rule for this chat, or null. Goes by the chat's id; by name only where the app gave no id. */
  static String find(Context c, String pkg, String id, String name) {
    String byName = null;
    for (String[] p : people(c, pkg)) {
      String had = p[0].substring(pkg.length() + 1);
      if (id != null && had.equals(id)) {
        if (!p[1].equals(name)) addPerson(c, p[0], name); // renamed, or a number that is now a contact
        return p[0];
      }
      if (p[1].equals(name) && (id == null || had.equals(name))) byName = p[0];
    }
    return byName;
  }

  static void addPerson(Context c, String key, String name) { prefs(c).edit().putString("n:" + key, name).apply(); }

  static void removePerson(Context c, String key) { prefs(c).edit().remove("n:" + key).remove("r:" + key).apply(); Front.changed(c); }

  static Rule load(Context c, String pkg) {
    Rule r = new Rule();
    switch (pkg) {
      case "com.whatsapp": r.lamps = 8; r.mode = 1; break;
      case Events.CALL: r.lamps = 31; r.mode = 3; r.time = UNTIL_READ; r.speed = 2; break;
      case Events.MISSED: r.lamps = 1; r.mode = 1; r.time = UNTIL_READ; r.speed = 0; break;
      case Events.LOW: r.lamps = 2; r.mode = 1; break;
      case Events.SMS: r.lamps = 16; r.mode = 1; break;
      case Events.CHARGE: r.lamps = 1; r.mode = 2; r.time = UNTIL_READ; r.speed = 0; r.level = 0; break;
      case Events.FULL: r.lamps = 8; r.time = UNTIL_READ; r.level = 0; break;
    }
    String s = prefs(c).getString("r:" + pkg, null);
    if (s != null) {
      String[] p = s.split(",");
      r.lamps = Integer.parseInt(p[0]); r.mode = Integer.parseInt(p[1]); r.time = Integer.parseInt(p[2]);
      r.speed = Integer.parseInt(p[3]); r.level = Integer.parseInt(p[4]);
      r.on = p.length < 6 || p[5].equals("1");
    }
    return r;
  }

  void save(Context c, String pkg) {
    prefs(c).edit().putString("r:" + pkg, lamps + "," + mode + "," + time + "," + speed + "," + level + "," + (on ? 1 : 0)).apply();
    Front.changed(c);
  }

  static String time(int t, String pkg) {
    pkg = app(pkg);
    if (t != UNTIL_READ) return TIMES[t];
    if (pkg.equals(Events.LOW)) return "10 min";
    return pkg.equals(Events.CALL) ? "While ringing" : pkg.equals(Events.CHARGE) || pkg.equals(Events.FULL) ? "All the time" : TIMES[t];
  }

  String summary(String pkg) { return !on ? "Off" : lamps == 0 ? "No lights" : MODES[mode] + ", " + time(time, pkg).toLowerCase(); }

  /** How bright a light is at this moment, 0 to 1. */
  float glow(int lamp, long t) {
    if (!has(lamp)) return 0;
    int p = new int[]{900, 500, 220}[speed];
    if (mode == 1) return t / p % 2 == 0 ? 1 : 0;
    if (mode == 2) return (float) (1 - Math.cos(Math.PI * t / p)) / 2;
    if (mode == 3) {
      int before = Integer.bitCount(lamps & ((1 << lamp) - 1));
      return t / p % Integer.bitCount(lamps) == before ? 1 : 0;
    }
    return 1;
  }

  /** Quiet hours for the front screen, as "23-7"; empty when off. */
  static String quiet(Context c) {
    SharedPreferences p = prefs(c);
    int from = p.getInt("from", 23), to = p.getInt("to", 7);
    return !p.getBoolean("quiet", true) || from == to ? "" : from + "-" + to;
  }

  /** Milliseconds until quiet hours begin; 0 while they last, -1 when off. */
  static long untilQuiet(Context c) {
    SharedPreferences p = prefs(c);
    if (!p.getBoolean("quiet", true)) return -1;
    Calendar n = Calendar.getInstance();
    return untilQuiet(p.getInt("from", 23), p.getInt("to", 7), n.get(Calendar.HOUR_OF_DAY) * 60 + n.get(Calendar.MINUTE));
  }

  /** The same for quiet hours between these two hours, at this minute of the day. -1 when both hours are the same. */
  static long untilQuiet(int fromHour, int toHour, int now) {
    int from = fromHour * 60, to = toHour * 60;
    if (from == to) return -1;
    if (from < to ? now >= from && now < to : now >= from || now < to) return 0;
    return ((from - now + 1440) % 1440) * 60000L;
  }
}
