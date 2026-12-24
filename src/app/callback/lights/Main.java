package app.callback.lights;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import java.io.File;
import java.util.*;

public class Main extends Activity {
  static final int HOME = 0, EDIT = 1, QUIET = 2, ADD = 3, PEOPLE = 4, HELPER = 5, MENU = 6, BATTERY = 7, TWEAKS = 8, UPDATES = 9, FRONT = 10, CITY = 11, GUIDE = 12, CITIES = 13;
  static final String ADD_ROW = "+", HELPER_ROW = "!";
  static final String LATEST = "https://github.com/hozemigel/callback-lights/releases/latest";
  static final String HELPER_URL = LATEST + "/download/lights-helper.rpm", APP_URL = LATEST + "/download/lights.apk";
  static final int WHITE = 0xffffffff, GREY = 0xffbababa, TEAL = 0xff8fcdd2, UNLIT = 0xff343a3d;
  static final int[] COLORS = {0xffc4605a, 0xffcb8850, 0xffcdb260, 0xff68a874, 0xff5a98bb};
  static final String[] NAMES = {"Red", "Orange", "Yellow", "Green", "Blue"};
  static final String[] FIELDS = {"Lights", "Mode", "Time", "Speed", "Brightness"};
  static final String[][] VALUES = {{"Off", "On"}, Rule.MODES, Rule.TIMES, Rule.SPEEDS, Rule.LEVELS};

  final List<String[]> apps = new ArrayList<>(); // package, name
  final List<String[]> more = new ArrayList<>(); // not in the list: package, name, why
  final List<String[]> everyone = new ArrayList<>(), chats = new ArrayList<>(); // who can get lights of their own here, and those that match: key, name, why
  String typed = "";
  /** Letters on the number keys; pressing the same key again soon gives the next one. */
  static final String[] KEYS = {" 0", "1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9"};
  static final int AGAIN = 1000;
  int lastKey = -1, presses;
  long pressed;
  int screen = MENU, app, sel, top, lamp, helperFrom = MENU;
  Rule rule = new Rule();
  boolean allowed;
  Screen view;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    view = new Screen(this);
    view.setFocusable(true);
    view.setFocusableInTouchMode(true); // or Android uses the first arrow key only to leave touch mode
    view.setDefaultFocusHighlightEnabled(false);
    setContentView(view);
    view.requestFocus();
  }

  @Override protected void onResume() {
    super.onResume();
    here = true;
    String on = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
    allowed = on != null && on.contains(getPackageName() + "/");
    if (screen == HOME) loadApps();
    // The helper reports in this folder. It has to be there without notification access too, or the helper is never seen.
    Events.dir(this).mkdirs();
    // Without that access nobody may be reading the numbers of callers: they do not stay behind.
    if (!allowed) for (String n : new String[]{"caller", "sender"}) new File(Events.dir(this), n).delete();
    check(false);
    view.invalidate();
  }

  // ---- updates: off unless chosen, and then only a look at GitHub when Lights is opened ----

  SharedPreferences up() { return getSharedPreferences("updates", MODE_PRIVATE); }
  boolean updates() { return up().getBoolean("on", false); }
  volatile boolean checking;
  long checkStart;
  /** Checking shows for at least a moment, or "Up to date" would just flash up. */
  boolean busy() { return checking || SystemClock.uptimeMillis() - checkStart < 1200; }

  void setUpdates(boolean on) { up().edit().putBoolean("on", on).apply(); if (on) check(true); view.invalidate(); }

  /** Asks GitHub which release is the newest, at most once a day unless asked now. Nothing else is sent. */
  void check(boolean now) {
    if (!updates() || checking) return;
    if (!now && System.currentTimeMillis() - up().getLong("checked", 0) < 24 * 3600 * 1000L) return;
    checking = true; checkStart = SystemClock.uptimeMillis();
    new Thread(() -> {
      String v = null;
      try {
        // The latest release sends the browser on to its tag, such as .../tag/v1.9.3: that is all we need.
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(LATEST).openConnection();
        c.setInstanceFollowRedirects(false); c.setRequestMethod("HEAD"); c.setConnectTimeout(15000); c.setReadTimeout(15000);
        String to = c.getHeaderField("Location");
        c.disconnect();
        v = versionFromRedirect(to);
      } catch (Exception e) { }
      SharedPreferences.Editor e = up().edit().putBoolean("failed", v == null);
      if (v != null) e.putString("latest", v).putLong("checked", System.currentTimeMillis());
      e.apply();
      checking = false;
      view.postInvalidate();
    }).start();
    view.invalidate();
  }

  /** The version at the end of the link to a release; null if it is no such link. */
  static String versionFromRedirect(String to) {
    return to != null && to.matches(".*/tag/v?[0-9]+(\\.[0-9]+)*") ? to.substring(to.lastIndexOf('/') + 1).replaceFirst("^v", "") : null;
  }

  String latest() { return up().getString("latest", ""); }
  /** The helper's version; helpers before 1.9.3 only said "1". */
  String helperVersion() { return Events.read(new File(Events.dir(this), "helper")); }
  /** The helper is from before this app: someone updated only the app. Known without internet. */
  boolean helperBehind() { return Events.helper(this) && newer(version(), helperVersion()); }
  boolean appOld() { return updates() && newer(latest(), version()); }
  boolean helperOld() { return updates() && Events.helper(this) && newer(latest(), helperVersion()); }

  /** What can be downloaded on the Updates page: name, link, what it says under it.
   *  With the helper one file is enough: the helper carries the app of the same version. */
  List<String[]> downloads() {
    List<String[]> l = new ArrayList<>();
    if (helperOld()) l.add(new String[]{"Lights " + latest() + " is out", HELPER_URL, "Press OK to download app and helper"});
    else if (appOld()) l.add(new String[]{"Lights " + latest() + " is out", APP_URL, "Press OK to download"});
    if (!l.isEmpty()) l.add(new String[]{"Separate files", LATEST, "Not recommended. Opens GitHub"});
    return l;
  }

  static boolean newer(String a, String than) {
    if (a.isEmpty()) return false;
    String[] x = a.split("\\."), y = than.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
      if (p != q) return p > q;
    }
    return false;
  }
  static int num(String s) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; } }

  String updatesSummary() {
    if (!updates()) return "Off. GitHub is not asked";
    if (busy()) return "Checking...";
    List<String[]> d = downloads();
    if (!d.isEmpty()) return d.get(0)[0];
    if (latest().isEmpty()) return up().getBoolean("failed", false) ? "Could not check" : "On";
    return "Up to date";
  }

  /** Only the notification part needs notification access. */
  boolean locked() { return !allowed && screen != MENU && screen != BATTERY && screen != TWEAKS && screen != HELPER && screen != UPDATES && screen != FRONT && screen != CITY && screen != CITIES && screen != GUIDE; }

  /** IPv6 on Wi-Fi as chosen here: "off", "on", or "" when never touched. The helper reads it. */
  File wifiFile() { return new File(getFilesDir(), "wifi-ipv6"); }
  String wifi() { return Events.read(wifiFile()); }
  void setWifi(boolean off) {
    try (java.io.FileWriter w = new java.io.FileWriter(wifiFile())) { w.write(off ? "off\n" : "on\n"); }
    catch (java.io.IOException e) { android.widget.Toast.makeText(this, "Could not save", android.widget.Toast.LENGTH_LONG).show(); }
    view.invalidate();
  }
  /** What the helper last did, so the page can say when it is done. */
  String wifiDone() { return Events.read(new File(Events.dir(this), "wifi")); }

  /** The phone's own blue light for chats: "on", or "off" / "" (the helper turns it off). The helper reads it. */
  File blueFile() { return new File(getFilesDir(), "blue-light"); }
  boolean blue() { return "on".equals(Events.read(blueFile())); }
  void setBlue(boolean on) {
    try (java.io.FileWriter w = new java.io.FileWriter(blueFile())) { w.write(on ? "on\n" : "off\n"); }
    catch (java.io.IOException e) { android.widget.Toast.makeText(this, "Could not save", android.widget.Toast.LENGTH_LONG).show(); }
    view.invalidate();
  }
  String blueDone() { return Events.read(new File(Events.dir(this), "blue")); }

  /** How bright the light behind the number keys is: off, a percentage or full, and when that was chosen. The helper reads it. */
  static final String[] KEYPAD = {"off", "2", "5", "10", "25", "50", "full"}, KEYPAD_NAMES = {"Off", "2 %", "5 %", "10 %", "25 %", "50 %", "Full"};
  File keypadFile() { return new File(getFilesDir(), "keypad-light"); }
  /** What the helper last did; "no" in front when the phone's system does not let it dim the light. */
  String keypadDone() { return Events.read(new File(Events.dir(this), "keypad-light")); }
  boolean keypadWaits() { return !keypadDone().endsWith(Events.read(keypadFile())); }
  /** The phone's own switch for that light, in its Settings. Only a helper that can dim says where it stands. */
  String keypadSwitch() { return Events.read(new File(Events.dir(this), "keypad-switch")); }
  int keypad() {
    int i = Arrays.asList(KEYPAD).indexOf(Events.read(keypadFile()).split(" ")[0]);
    if (keypadWaits()) return Math.max(i, 0);
    return keypadSwitch().equals("off") ? 0 : i > 0 ? i : KEYPAD.length - 1;
  }
  void setKeypad(int i) {
    if (keypadSwitch().isEmpty()) return;
    try (java.io.FileWriter w = new java.io.FileWriter(keypadFile())) { w.write(KEYPAD[i] + " " + System.currentTimeMillis() + "\n"); }
    catch (java.io.IOException e) { android.widget.Toast.makeText(this, "Could not save", android.widget.Toast.LENGTH_LONG).show(); }
    view.invalidate();
  }

  /** Where sound goes: "auto" (the phone decides), "speaker" or "bluetooth". The helper reads it. */
  static final String[] SOUND = {"auto", "speaker", "bluetooth"}, SOUND_NAMES = {"Auto", "Speaker", "Bluetooth"};
  File soundFile() { return new File(getFilesDir(), "sound"); }
  int sound() { int i = Arrays.asList(SOUND).indexOf(Events.read(soundFile())); return Math.max(i, 0); }
  void setSound(int i) {
    try (java.io.FileWriter w = new java.io.FileWriter(soundFile())) { w.write(SOUND[i] + "\n"); }
    catch (java.io.IOException e) { android.widget.Toast.makeText(this, "Could not save", android.widget.Toast.LENGTH_LONG).show(); }
    view.invalidate();
  }
  String soundDone() { return Events.read(new File(Events.dir(this), "sound")); }
  /** Where sound goes right now, as the helper last heard from the phone. */
  String soundNow() {
    String r = Events.read(new File(Events.dir(this), "route"));
    if (r.startsWith("bluetooth")) return "Bluetooth";
    if (r.equals("speaker")) return "Speaker";
    if (r.startsWith("head")) return "Headphones";
    if (r.equals("earpiece")) return "Earpiece";
    return r;
  }

  /** The phone has no Bluetooth device it could send sound to. A helper before 1.9.9 does not say. */
  boolean noBluetooth() { return "no".equals(Events.read(new File(Events.dir(this), "bluetooth"))); }

  /** Left and right on a Tweaks row. */
  void tweak(int d) {
    if (sel == 0) setKeypad((keypad() + d + KEYPAD.length) % KEYPAD.length);
    else if (sel == 1) setSound((sound() + d + SOUND.length) % SOUND.length);
    else if (sel == 2) setWifi(!"off".equals(wifi()));
    else setBlue(!blue());
  }

  // ---- front screen: what is chosen here the helper gives to the phone's home screen ----

  Front front = new Front();
  static final int WEATHER = 5; // its row, the last one

  /** A helper before 2.0 knows nothing of it. */
  boolean frontReady() { return Events.helper(this) && !Front.done(this).isEmpty(); }

  void frontPage(int row) { front = Front.load(this); screen = FRONT; sel = row; view.invalidate(); }

  /** Left and right on a row; OK too, but on Weather that leads to the cities. */
  void tune(int i, int d) {
    if (i == 0) front.on = !front.on || front.gaveUp(this);
    else if (i == 1) front.plain = !front.plain;
    else if (i == 2) front.mine = !front.mine;
    else if (i == 3) front.hidden = !front.hidden;
    else if (i == 4) front.dark = !front.dark;
    else if (front.city.isEmpty()) { cities(); return; }
    else front.turn(d);
    keep();
  }

  void keep() {
    if (!front.save(this)) android.widget.Toast.makeText(this, "Could not save", android.widget.Toast.LENGTH_LONG).show();
    view.invalidate();
  }

  /** While the weather is chosen here, the front screen starts with it when the phone is closed. The helper reads this. */
  Boolean showing;
  boolean here;
  void show() {
    boolean now = here && front.on && !front.place.isEmpty() && (screen == FRONT && sel == WEATHER || screen == CITIES || screen == CITY);
    if (showing != null && showing == now) return;
    showing = now;
    try (java.io.FileWriter w = new java.io.FileWriter(new File(getFilesDir(), "show"))) { w.write(now ? System.currentTimeMillis() + "\n" : ""); }
    catch (java.io.IOException e) { } // it starts with the clock, as always
  }

  String frontSummary() {
    if (!Events.helper(this)) return "Clock, music, messages. Needs the helper";
    if (!frontReady()) return "Clock, music, messages. Update the helper";
    Front f = Front.load(this);
    return f.on && f.old(this) ? "Update Sailfish OS first" : f.on && !f.gaveUp(this) ? "On" : "Off";
  }

  final List<String[]> found = new ArrayList<>(); // cities: place, name, where it is
  boolean looking, lost;
  int asking;

  /** What the front screen shows and what the volume keys do there: picture, name, words. */
  static final String[][] PAGES = {
    {"clock", "Clock", "Date, time, battery, signal.", "Volume up: next page.", "Volume down: page before."},
    {"message", "Messages, missed calls", "Volume down: clear it.", "It asks first: down again is", "yes, up is no."},
    {"call", "Calls", "Who is calling, also from", "WhatsApp and other apps.", "Open the phone to answer."},
    {"alarm", "Alarm", "When it rings, volume up or", "down snoozes it. You set it", "in the phone's own Clock."},
    {"music", "Music", "Volume up: next song.", "Volume down: song before.", "Held a moment: other pages."},
    {"weather", "Weather", "Your cities, after the clock", "and the alarm. Pick them on", "the Weather row, up to three."},
    {"charge", "Charging, low battery", "Comes by itself when you", "plug in, and when 15 % or", "less is left."}};

  void guide() { screen = GUIDE; sel = 0; view.invalidate(); }

  /** The cities there are, or without any the search for one. */
  void cities() { if (front.places.isEmpty()) search(); else { screen = CITIES; sel = Math.max(0, front.places.indexOf(front.city)); view.invalidate(); } }

  void search() { screen = CITY; lastKey = -1; type(""); }

  void city(int i) {
    if (i >= front.places.size()) { search(); return; }
    front.choose(front.places.get(i)); keep(); frontPage(WEATHER);
  }

  void removeCity(int i) {
    if (i >= front.places.size()) return;
    front.remove(i); keep();
    if (front.places.isEmpty()) frontPage(WEATHER); else sel = Math.min(i, front.places.size() - 1);
  }

  /** Asks once nothing was typed for a moment, as one letter can take a few presses. */
  void look() {
    String s = typed.trim();
    int now = ++asking;
    found.clear(); lost = false; looking = s.length() > 1;
    if (looking) view.postDelayed(() -> { if (now == asking && screen == CITY) new Thread(() -> {
      List<String[]> l = Front.cities(s);
      view.post(() -> {
        if (now != asking) return; // typed on
        looking = false; lost = l == null;
        if (l != null) found.addAll(l);
        view.invalidate();
      });
    }).start(); }, 800);
  }

  void pick(int i) {
    if (i >= found.size()) return;
    front.add(found.get(i)[0], found.get(i)[2]); keep(); frontPage(WEATHER);
  }

  int milliamps() { try { return Math.abs(Integer.parseInt(Events.read(new File(Events.batteryDir, "current_now")))) / 1000; } catch (NumberFormatException e) { return 0; } }

  /** How fast it charges, in watts. */
  String charge() {
    int ma = milliamps();
    float volts;
    try { volts = Integer.parseInt(Events.read(new File(Events.batteryDir, "voltage_now"))) / 1e6f; } catch (NumberFormatException e) { return ma + " mA"; }
    return String.format(Locale.US, "%.1f W", ma * volts / 1000);
  }

  long asked;
  /** Asks the helper for fresh numbers, now and then while the Battery page is open. */
  void ask() {
    long now = SystemClock.elapsedRealtime();
    if (now - asked < 5000) return;
    asked = now;
    try (java.io.FileWriter w = new java.io.FileWriter(new File(getFilesDir(), "battery-ask"))) { w.write(now + "\n"); } catch (java.io.IOException e) { }
  }

  /** What the helper last counted since the phone was unplugged. */
  Map<String, Integer> batteryStats() {
    Map<String, Integer> v = new HashMap<>();
    for (String kv : Events.read(new File(Events.dir(this), "battery-stats")).split(" ")) {
      int e = kv.indexOf('=');
      if (e > 0) try { v.put(kv.substring(0, e), Integer.parseInt(kv.substring(e + 1))); } catch (NumberFormatException x) { }
    }
    return v;
  }

  /** Battery temperature in °C, or -99 when the phone does not say. */
  int temperature() { try { return Math.round(Integer.parseInt(Events.read(new File(Events.batteryDir, "temp"))) / 10f); } catch (NumberFormatException e) { return -99; } }

  String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; } }

  static String duration(int s) { int h = s / 3600, m = s / 60 % 60; return h > 0 ? h + " h " + m + " min" : m + " min"; }

  @Override protected void onPause() { super.onPause(); Player.stop("test"); here = false; show(); }

  void loadApps() {
    PackageManager pm = getPackageManager();
    apps.clear(); more.clear();
    Set<String> seen = new HashSet<>();
    for (ResolveInfo i : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
      String p = i.activityInfo.packageName;
      boolean system = (i.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
      if (p.equals(getPackageName()) || !seen.add(p)) continue;
      String name = i.activityInfo.applicationInfo.loadLabel(pm).toString();
      Boolean said = Rule.listed(this, p);
      boolean sends = Rule.own(this, p) || Rule.prefs(this).contains("s:" + p) || canNotify(pm, p);
      if (said != null ? said : !system && sends) apps.add(new String[]{p, name});
      else more.add(new String[]{p, name, said != null ? "Removed" : sends ? "System app" : "No notifications"});
    }
    if (Events.helper(this)) for (String[] e : Events.ROWS)
      if (Boolean.FALSE.equals(Rule.listed(this, e[0]))) more.add(new String[]{e[0], e[1], "Removed"});
    more.sort((x, y) -> x[1].compareToIgnoreCase(y[1]));
    apps.sort((x, y) -> {
      boolean a = Rule.own(this, x[0]), b = Rule.own(this, y[0]);
      return a != b ? (a ? -1 : 1) : x[1].compareToIgnoreCase(y[1]);
    });
    if (Events.helper(this)) for (int i = Events.ROWS.length - 1; i >= 0; i--)
      if (!Boolean.FALSE.equals(Rule.listed(this, Events.ROWS[i][0]))) apps.add(0, Events.ROWS[i]);
    for (int i = apps.size() - 1; i >= 0; i--) apps.addAll(i + 1, Rule.people(this, apps.get(i)[0]));
    apps.add(new String[]{ADD_ROW, "Add to list"});
    // Where Calls and SMS will be once the helper is there, so nobody has to scroll for it.
    if (!Events.helper(this)) apps.add(0, new String[]{HELPER_ROW, "Calls, SMS, charging"});
    if (screen == HOME) sel = Math.min(sel, apps.size() - 1);
  }

  /** Since Android 13 an app has to ask before it can send any. Older ones may always send. */
  static boolean canNotify(PackageManager pm, String pkg) {
    try {
      PackageInfo i = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS);
      return i.applicationInfo.targetSdkVersion < 33
        || i.requestedPermissions != null && Arrays.asList(i.requestedPermissions).contains("android.permission.POST_NOTIFICATIONS");
    } catch (PackageManager.NameNotFoundException e) { return true; }
  }

  // ---- what the keys do ----

  int count() { return screen == MENU ? ROWS.length : screen == FRONT ? (frontReady() ? WEATHER + 1 : 1) : screen == CITY ? found.size() : screen == CITIES ? Math.min(Front.MOST, front.places.size() + 1) : screen == GUIDE ? PAGES.length - 2 : screen == UPDATES ? 1 + (busy() ? 0 : downloads().size()) : screen == BATTERY ? 1 : screen == TWEAKS ? (Events.helper(this) ? 4 : 1) : screen == HOME ? apps.size() : screen == ADD ? more.size() : screen == PEOPLE ? chats.size() : screen == QUIET ? 3 : removeRow() + 1; }

  /** On the page of an app, calls or SMS, row 6 leads to its people. */
  boolean hasPeople() { String k = apps.get(app)[0]; return !Rule.isPerson(k) && (!k.startsWith("@") || k.equals(Events.CALL) || k.equals(Events.MISSED) || k.equals(Events.SMS)); }

  int removeRow() { return hasPeople() ? 7 : 6; }

  void people() {
    Player.stop("test");
    String pkg = apps.get(app)[0];
    SharedPreferences had = Rule.prefs(this);
    everyone.clear();
    Set<String> names = new HashSet<>();
    for (String[] p : Rule.people(this, pkg)) names.add(p[1]);
    for (Map.Entry<String, String> e : Listener.recent.entrySet()) {
      if (!Rule.app(e.getKey()).equals(pkg) || had.contains("n:" + e.getKey()) || had.contains("n:" + Rule.person(pkg, e.getValue()))) continue;
      everyone.add(0, new String[]{e.getKey(), e.getValue(), "Wrote recently"});
      names.add(e.getValue());
    }
    // Messengers show a contact under the name it has in the contacts, so the name is enough.
    for (String n : Contacts.names(this)) if (!names.contains(n)) everyone.add(new String[]{Rule.person(pkg, n), n, "Contact"});
    screen = PEOPLE; lastKey = -1; type("");
  }

  void type(String s) {
    typed = s; sel = 0; top = 0; chats.clear();
    if (screen == CITY) look();
    else for (String[] p : everyone) if (s.isEmpty() || Contacts.matches(p[1], s)) chats.add(p);
    view.invalidate();
  }

  void press(int digit, long when) {
    boolean again = digit == lastKey && when - pressed < AGAIN && !typed.isEmpty();
    presses = again ? presses + 1 : 0; lastKey = digit; pressed = when;
    type((again ? typed.substring(0, typed.length() - 1) : typed) + KEYS[digit].charAt(presses % KEYS[digit].length()));
    view.postInvalidateDelayed(AGAIN); // the cursor shows when the next letter can come
  }

  void erase() { lastKey = -1; type(typed.substring(0, typed.length() - 1)); }

  /** To the next or previous first letter. */
  void letter(int d) {
    if (chats.isEmpty()) return;
    int n = chats.size(), i = sel;
    do i = (i + d + n) % n; while (i != sel && initial(i).equals(initial(sel)));
    if (d < 0) while (i > 0 && initial(i - 1).equals(initial(i))) i--;
    sel = i; view.invalidate();
  }

  String initial(int i) { String[] p = chats.get(i); return p[2] + p[1].substring(0, p[1].offsetByCodePoints(0, 1)).toUpperCase(); }

  void choose() {
    if (!Contacts.allowed(this)) requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 1);
    people();
  }

  @Override public void onRequestPermissionsResult(int code, String[] what, int[] said) { if (screen == PEOPLE) people(); }

  /** A person starts with the lights of the app, ready to be changed. */
  void addPerson(int i) {
    if (i >= chats.size()) return;
    String key = chats.get(i)[0];
    Rule r = Rule.load(this, apps.get(app)[0]);
    r.on = true; r.save(this, key);
    Rule.addPerson(this, key, chats.get(i)[1]);
    home(key); open(sel);
  }

  void home(String pkg) {
    screen = HOME; sel = 0; loadApps();
    for (int i = 0; i < apps.size(); i++) if (apps.get(i)[0].equals(pkg)) sel = i;
    view.invalidate();
  }

  void add(int i) {
    if (i >= more.size()) return;
    String pkg = more.get(i)[0];
    Rule.list(this, pkg, true); charging(pkg); home(pkg);
  }

  void remove() {
    Player.stop("test");
    int at = app;
    String key = apps.get(app)[0];
    if (Rule.isPerson(key)) { Rule.removePerson(this, key); home(Rule.app(key)); return; }
    Rule.list(this, apps.get(app)[0], false); charging(apps.get(app)[0]); home(""); sel = Math.min(at, apps.size() - 1);
  }

  void open(int i) {
    if (apps.get(i)[0].equals(ADD_ROW)) { screen = ADD; sel = 0; view.invalidate(); return; }
    if (apps.get(i)[0].equals(HELPER_ROW)) { helperPage(HOME); return; }
    app = i; rule = Rule.load(this, apps.get(i)[0]); screen = EDIT; sel = 0; lamp = rule.lamps == 0 ? 0 : Integer.numberOfTrailingZeros(rule.lamps); view.invalidate(); }

  void helperPage(int from) { helperFrom = from; screen = HELPER; sel = 0; view.invalidate(); }

  /** The pages of the menu, from the top. onDraw has their words in the same order. */
  static final int[] ROWS = {FRONT, HOME, TWEAKS, BATTERY, HELPER, UPDATES};

  /** The menu, on the row of this page. */
  void menu(int page) { screen = MENU; sel = 0; while (ROWS[sel] != page) sel++; view.invalidate(); }

  void openMenu(int row) {
    if (ROWS[row] == HOME) home("");
    else if (ROWS[row] == FRONT) frontPage(0);
    else if (ROWS[row] == HELPER) helperPage(MENU);
    else { screen = ROWS[row]; sel = 0; view.invalidate(); }
  }

  void back() {
    Player.stop("test");
    if (screen == MENU) { finish(); return; }
    if (screen == HOME || screen == FRONT || screen == BATTERY || screen == TWEAKS || screen == UPDATES || screen == HELPER && helperFrom == MENU) { menu(screen); return; }
    if (screen == GUIDE) { frontPage(0); return; }
    if (screen == HELPER && helperFrom == FRONT) { frontPage(0); return; }
    if (screen == HELPER && (helperFrom == BATTERY || helperFrom == TWEAKS)) { screen = helperFrom; sel = 0; view.invalidate(); return; }
    if ((screen == PEOPLE || screen == CITY) && !typed.isEmpty()) { erase(); return; }
    if (screen == CITY) { asking++; if (front.places.isEmpty()) frontPage(WEATHER); else { cities(); sel = front.places.size(); } return; }
    if (screen == CITIES) { frontPage(WEATHER); return; }
    if (screen == PEOPLE) { open(app); sel = 6; return; }
    home(screen == EDIT ? apps.get(app)[0] : screen == ADD ? ADD_ROW : screen == HELPER && !Events.helper(this) ? HELPER_ROW : "");
  }

  void action() {
    if (screen == FRONT) { guide(); return; }
    if (screen == CITIES) { removeCity(sel); return; }
    if (locked()) return;
    if (screen == HELPER) { if (!Events.helper(this) || helperBehind()) download(); }
    else if (screen == UPDATES) check(true);
    else if (screen == HOME) { screen = QUIET; sel = 0; }
    else if (screen == EDIT) { if ("test".equals(Player.key)) Player.stop("test"); else Player.play(this, rule, "test"); }
    view.invalidate();
    view.postInvalidateDelayed(80); // the player answers from its own thread
  }

  void ok() {
    if (locked()) startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    else if (screen == MENU) openMenu(sel);
    else if (screen == FRONT) { if (!frontReady()) helperPage(FRONT); else if (sel == WEATHER) cities(); else tune(sel, 1); }
    else if (screen == CITIES) city(sel);
    else if (screen == CITY) pick(sel);
    else if (screen == GUIDE) return;
    else if (screen == BATTERY) { if (!Events.helper(this)) helperPage(BATTERY); }
    else if (screen == TWEAKS) { if (Events.helper(this)) tweak(1); else helperPage(TWEAKS); }
    else if (screen == UPDATES) { if (sel == 0) setUpdates(!updates()); else get(sel - 1); }
    else if (screen == HOME) open(sel);
    else if (screen == HELPER) { if (Events.helper(this) && !helperBehind()) home(Events.ROWS[0][0]); else download(); }
    else if (screen == ADD) add(sel);
    else if (screen == EDIT && sel == 0) toggle(lamp);
    else if (screen == PEOPLE) addPerson(sel);
    else if (screen == EDIT && sel == removeRow()) remove();
    else if (screen == EDIT && sel == 6) choose();
    else change(1);
  }

  /** The phone hands the link to the Sailfish browser, which saves the file in Downloads. */
  /** Download was pressed: from then on the page says where the file is. */
  boolean fetched;
  void download() { fetched = true; open(HELPER_URL); }

  void get(int i) { List<String[]> d = downloads(); if (i < d.size()) open(d.get(i)[1]); }

  void open(String url) {
    try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
    catch (ActivityNotFoundException e) { android.widget.Toast.makeText(this, "No browser found", android.widget.Toast.LENGTH_LONG).show(); }
  }

  void toggle(int i) { lamp = i; sel = 0; rule.lamps ^= 1 << i; saved(); }

  void saved() { Player.stop("test"); rule.save(this, apps.get(app)[0]); charging(apps.get(app)[0]); view.invalidate(); }

  /** Charging may be lit right now: let it follow the change. */
  void charging(String pkg) { if (pkg.equals(Events.CHARGE) || pkg.equals(Events.FULL)) Events.battery(getApplicationContext(), false); }

  void change(int d) {
    if (screen == PEOPLE) { letter(d); return; }
    if (screen == TWEAKS) { if (Events.helper(this)) tweak(d); return; }
    if (screen == FRONT) { if (frontReady()) tune(sel, d); return; }
    if (screen == BATTERY || screen == CITY || screen == CITIES || screen == GUIDE) return;
    if (screen == UPDATES) { if (sel == 0) setUpdates(!updates()); return; }
    if (screen == MENU || screen == HELPER || screen == HOME || screen == ADD || screen == EDIT && sel >= 6) return;
    if (screen == QUIET) {
      SharedPreferences p = Rule.prefs(this);
      if (sel == 0) p.edit().putBoolean("quiet", !p.getBoolean("quiet", true)).apply();
      else { String k = sel == 1 ? "from" : "to"; p.edit().putInt(k, (p.getInt(k, sel == 1 ? 23 : 7) + d + 24) % 24).apply(); }
      Front.changed(this);
      view.invalidate();
      return;
    }
    if (sel == 0) { lamp = (lamp + d + 5) % 5; view.invalidate(); return; }
    int n = VALUES[sel - 1].length;
    if (sel == 1) rule.on = !rule.on;
    if (sel == 2) rule.mode = (rule.mode + d + n) % n;
    if (sel == 3) rule.time = (rule.time + d + n) % n;
    if (sel == 4) rule.speed = (rule.speed + d + n) % n;
    if (sel == 5) rule.level = (rule.level + d + n) % n;
    saved();
  }

  @Override public boolean dispatchKeyEvent(KeyEvent e) {
    int k = e.getKeyCode();
    boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0;
    if ((screen == PEOPLE || screen == CITY) && !locked()) {
      int ch = Character.toLowerCase(e.getUnicodeChar());
      if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { if (first) press(k - KeyEvent.KEYCODE_0, e.getEventTime()); return true; }
      if (Character.isLetterOrDigit(ch)) { if (first) { lastKey = -1; type(typed + (char) ch); } return true; }
      if (k == KeyEvent.KEYCODE_DEL) { if (down && !typed.isEmpty()) erase(); return true; }
    }
    switch (k) {
      // On release, or the release would land in whatever is behind us.
      case KeyEvent.KEYCODE_BACK: if (!down) back(); return true;
      case KeyEvent.KEYCODE_MENU: if (first) action(); return true;
      case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (first) ok(); return true;
      case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
        if (down && !locked()) { int n = Math.max(1, count()); sel = (sel + (k == KeyEvent.KEYCODE_DPAD_UP ? n - 1 : 1)) % n; view.invalidate(); }
        return true;
      case KeyEvent.KEYCODE_DPAD_LEFT: if (down && !locked()) change(-1); return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT: if (down && !locked()) change(1); return true;
    }
    return super.dispatchKeyEvent(e);
  }

  // ---- what it looks like: one 320 wide page, drawn in dp ----

  static class Screen extends View {
    final Main m;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final List<Object[]> taps = new ArrayList<>();
    final Shader glow = new RadialGradient(0, 0, 1, new int[]{0x943aa9b1, 0x4d3aa9b1, 0x003aa9b1}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
    float H;

    Screen(Main m) { super(m); this.m = m; p.setTypeface(Typeface.createFromAsset(m.getAssets(), "SourceSans3-Regular.ttf")); }

    void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align a, float max) {
      p.setTextSize(size); p.setColor(color); p.setTextAlign(a);
      if (p.measureText(s) > max) { int n = p.breakText(s, true, max - p.measureText("…"), null); s = s.substring(0, n).trim() + "…"; }
      c.drawText(s, x, y, p);
    }

    void tap(float l, float t, float r, float b, Runnable f) { taps.add(new Object[]{new RectF(l, t, r, b), f}); }

    void selected(Canvas c, float y, float h) {
      c.save(); c.clipRect(0, y, 320, y + h); c.translate(128, y + h / 2); c.scale(198, h * .7f);
      p.setColor(WHITE); p.setShader(glow); c.drawCircle(0, 0, 1, p); p.setShader(null); c.restore();
    }

    void arrow(Canvas c, float x, float y, int d, int color) {
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(color);
      c.drawLine(x - 3 * d, y - 6, x + 3 * d, y, p); c.drawLine(x + 3 * d, y, x - 3 * d, y + 6, p);
      p.setStyle(Paint.Style.FILL);
    }

    /** Something is being done: a small arc turns at the end of the title line, on every page in the same place, with room around it. */
    void spinner(Canvas c) {
      RectF r = new RectF(288, 16, 304, 32);
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setStrokeCap(Paint.Cap.ROUND);
      p.setColor(UNLIT); c.drawOval(r, p);
      p.setColor(TEAL); c.drawArc(r, SystemClock.uptimeMillis() % 1100 * 360f / 1100, 90, false, p);
      p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
      postInvalidateDelayed(16);
    }

    long asked, turning;
    /** The helper is mostly done at once, and an arc would only flash up: it comes after a moment, and then stays for one. */
    boolean slow(boolean pending) {
      long now = SystemClock.uptimeMillis();
      if (!pending) asked = 0; else if (asked == 0) asked = now;
      if (pending && turning == 0 && now - asked >= 400) turning = now;
      if (!pending && now - turning >= 600) turning = 0;
      if (pending) postInvalidateDelayed(100);
      return turning != 0;
    }

    void option(Canvas c, int i, float y, float h, String label, String value) {
      boolean on = m.sel == i;
      if (on) selected(c, y, h);
      text(c, label, 16, y + h / 2 + 7, 20, WHITE, Paint.Align.LEFT, 134);
      arrow(c, 170, y + h / 2, -1, on ? WHITE : GREY); arrow(c, 298, y + h / 2, 1, on ? WHITE : GREY);
      text(c, value, 234, y + h / 2 + 7, 19, on ? 0xffd9eef0 : GREY, Paint.Align.CENTER, 112);
      tap(148, y, 200, y + h, () -> { m.sel = i; m.change(-1); });
      tap(200, y, 320, y + h, () -> { m.sel = i; m.change(1); });
    }

    /** First row to draw so that the selected one is in view. */
    int scroll(int n) {
      int fit = (int) ((H - 90) / 56);
      m.top = Math.max(0, Math.min(Math.max(m.sel - fit + 1, Math.min(m.top, m.sel)), n - fit));
      return Math.min(n, m.top + fit);
    }

    void row(Canvas c, int i, float y, String name, String sub, float max) { row(c, i, y, 36, name, sub, max); }

    void row(Canvas c, int i, float y, float x, String name, String sub, float max) {
      boolean on = i == m.sel;
      if (on) { selected(c, y, 56); p.setColor(WHITE); c.drawCircle(x - 15, y + 28, 5, p); }
      text(c, name, x, y + 25, 22, WHITE, Paint.Align.LEFT, max);
      text(c, sub, x, y + 44, 15, on ? 0xffd9eef0 : GREY, Paint.Align.LEFT, max);
    }

    /** Label on the left, value on the right, one per line. */
    void table(Canvas c, float y, String... pairs) {
      for (int i = 0; i + 1 < pairs.length; i += 2, y += 26) {
        text(c, pairs[i], 16, y, 17, GREY, Paint.Align.LEFT, 160);
        text(c, pairs[i + 1], 304, y, 17, WHITE, Paint.Align.RIGHT, 140);
      }
    }

    void note(Canvas c, float y, String... lines) { for (String s : lines) { text(c, s, 16, y, 17, GREY, Paint.Align.LEFT, 290); y += 23; } }

    // The front screen in small, made by dev/front-preview.js with the front screen's own drawing code.
    static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZČĆŠŽĐ0123456789-.' ", WIDTHS = "444444443444554444454555554445543444444443112";
    static final int TEXT = 118;
    final Map<String, Bitmap> pictures = new HashMap<>();

    Bitmap picture(String name) {
      if (!pictures.containsKey(name)) try (java.io.InputStream in = m.getAssets().open("front/" + name + ".png")) { pictures.put(name, BitmapFactory.decodeStream(in)); }
      catch (java.io.IOException e) { pictures.put(name, null); }
      return pictures.get(name);
    }

    /** Pixel for pixel as on the front screen. No name: dark. Not on: faint. */
    void preview(Canvas c, float y, String name, String city, boolean on) {
      float px = 320f / getWidth(), w = 128 * px, h = 160 * px;
      p.setColor(UNLIT); c.drawRect(16 - px, y - px, 16 + w + px, y + h + px, p);
      p.setColor(0xff000000); c.drawRect(16, y, 16 + w, y + h, p);
      Bitmap b = name == null ? null : picture(name);
      if (b == null) return;
      p.setFilterBitmap(false); p.setAlpha(on ? 255 : 90);
      c.drawBitmap(b, null, new RectF(16, y, 16 + w, y + h), p);
      if (!city.isEmpty()) word(c, city, 16, y + 124 * px, px);
      p.setAlpha(255);
    }

    /** The city below the sky, in the front screen's letters: a dot is two pixels wide. */
    void word(Canvas c, String s, float x, float y, float px) {
      StringBuilder o = new StringBuilder();
      for (char a : s.toUpperCase(Locale.ROOT).replace('Ł', 'L').replace('Ø', 'O').replace("Æ", "AE").replace("Œ", "OE").toCharArray()) {
        if (LETTERS.indexOf(a) < 0) a = java.text.Normalizer.normalize("" + a, java.text.Normalizer.Form.NFD).charAt(0);
        if (LETTERS.indexOf(a) >= 0) o.append(a);
      }
      s = o.toString();
      while (wide(s) > 64) s = s.substring(0, s.lastIndexOf(' ') > 0 ? s.lastIndexOf(' ') : s.length() - 1);
      Bitmap b = picture("letters");
      p.setColorFilter(new PorterDuffColorFilter(0xff5ab9ff, PorterDuff.Mode.SRC_IN));
      int at = (64 - wide(s)) / 2;
      for (char a : s.toCharArray()) {
        int i = LETTERS.indexOf(a);
        if (b != null) c.drawBitmap(b, new Rect(i * 6, 0, i * 6 + 5, 8), new RectF(x + at * 2 * px, y, x + (at + 5) * 2 * px, y + 16 * px), p);
        at += WIDTHS.charAt(i) - '0' + 1;
      }
      p.setColorFilter(null);
    }

    static int wide(String s) { int w = -1; for (char a : s.toCharArray()) w += WIDTHS.charAt(LETTERS.indexOf(a)) - '0' + 1; return w; }

    /** What is being typed, with a cursor when the next letter can come. */
    String search(String hint) {
      return m.typed.isEmpty() ? hint : "Search: " + m.typed.substring(0, 1).toUpperCase() + m.typed.substring(1) + (m.lastKey >= 0 && SystemClock.uptimeMillis() - m.pressed < AGAIN ? "" : "|");
    }

    @Override protected void onDraw(Canvas c) {
      float d = getWidth() / 320f;
      H = getHeight() / d; c.scale(d, d); c.drawColor(0xff101315); taps.clear();
      String title = "Notifications", left = "Back", right = "";
      boolean helper = Events.helper(m), waits = false, turns = false; // waits for the helper, for the internet
      m.show();
      if (m.screen == MENU) {
        title = "Lights"; left = "Exit";
        String[][] rows = {
          {"Front screen", m.frontSummary()},
          {"Notifications", m.allowed ? "Colours for each app" : "Needs notification access"},
          {"Tweaks", helper ? "Keypad backlight and more" : "Keypad backlight. Needs the helper"},
          {"Battery", Events.read(new File(Events.batteryDir, "capacity")) + " %, " + (Events.read(new File(Events.batteryDir, "status")).equals("Charging") ? "charging " + m.charge() : "using " + m.milliamps() + " mA")},
          {"Helper", helper ? (m.helperBehind() ? "Older than Lights. Update it" : "Installed") : "Calls, SMS, charging. Not installed"},
          {"Updates", m.updatesSummary()}};
        for (int i = 0; i < 6; i++) { float y = 46 + i * 56; int at = i; row(c, i, y, rows[i][0], rows[i][1], i == 5 ? 200 : 270); tap(0, y, 320, y + 56, () -> m.openMenu(at)); }
        text(c, "Version " + m.version(), 304, 46 + 5 * 56 + 44, 15, m.sel == 5 ? 0xffd9eef0 : GREY, Paint.Align.RIGHT, 90); // on the Updates row
        postInvalidateDelayed(helper ? 2000 : 1000); // live battery numbers; notices when the helper is installed
      } else if (m.screen == FRONT && !m.frontReady()) {
        title = "Front screen"; right = "Help";
        note(c, 76, "Clock, messages, calls, alarm, music", "and weather in retro dots, on the", "outer screen of the closed phone.", "");
        if (helper) note(c, 168, "It needs the newest helper.", "Press OK to download it.");
        else note(c, 168, "It needs the helper, because that", "screen is on the Sailfish side.", "Press OK to install it.");
        preview(c, 252, "clock", "", true);
        tap(0, 46, 320, H - 44, () -> m.helperPage(FRONT));
        postInvalidateDelayed(1000); // notices when it is there
      } else if (m.screen == FRONT) {
        title = "Front screen"; right = "Help";
        Front f = m.front;
        String done = Front.done(m), city = Front.name(f.place);
        boolean old = f.on && f.old(m), failed = f.gaveUp(m), on = f.on && !failed;
        waits = Front.file(m).exists() && !done.endsWith(" " + f.id);
        String[][] rows = {{"Front screen", on ? "On" : "Off"}, {"Signal, Wi-Fi", f.plain ? "Hidden" : "Shown"}, {"Apps", f.mine ? "My apps" : "All"}, {"Names", f.hidden ? "Hidden" : "Shown"},
          {"New message", f.dark ? "Stays dark" : "Lights up"}, {"Weather", city.isEmpty() ? "Off" : city}};
        for (int i = 0; i < rows.length; i++) option(c, i, 42 + i * 37, 37, rows[i][0], rows[i][1]);
        String[][] words = {
          old ? new String[]{"Update Sailfish OS first:", "Settings, System, Sailfish", "OS updates. Yours is too old", "to show this. Then turn it", "on here again."}
            : failed ? new String[]{"It turned itself off: the", "phone's home screen had", "trouble with it. Turn it on", "to try once more."}
            : on ? new String[]{"Clock, messages, calls,", "alarm, music and charging", "are all on. Weather needs", "a city. Help shows them", "all, and what the keys do."}
            : new String[]{"Clock, messages, calls,", "alarm, music, weather and", "charging in retro dots.", "Off: the phone's own screen.", "Help shows how it works."},
          m.helperBehind() ? new String[]{"This needs the newest", "helper: choose Helper in", "the menu and press Update."}
            : new String[]{"Shown: the mobile signal,", "LTE or 3G, and Wi-Fi above", "the clock.", "Hidden: only the date, time", "and battery."},
          {"All: every app shows.", "My apps: only those with", "lights on in Notifications,", "so no news you don't need.", "Calls always show."},
          {"Shown: who wrote.", "Hidden: only the app and", "how many, so nobody", "reads names from your", "closed phone."},
          {"Lights up: the closed phone", "shows it for ten seconds, but", "not in quiet hours.", "Stays dark: you see it when", "you press a volume key."},
          f.places.isEmpty() ? new String[]{"Press OK to pick your city.", "The forecast is from", "open-meteo.com, once an", "hour at most.", "Off: nothing is asked."}
            : city.isEmpty() ? new String[]{"Off: nothing is asked.", "Left, right: your cities.", "OK: add or remove one."}
            : new String[]{"Left, right: your cities, or", "Off. OK: add or remove one.", on ? "Close the phone now and" : "Turn on the front screen", on ? "this city shows first." : "above to see it there.", "From open-meteo.com."}};
        String clock = f.plain ? "plain" : "clock";
        String[] pictures = {clock, clock, f.mine ? "message" : "news", f.hidden ? "hidden" : "message", f.dark ? null : f.hidden ? "hidden" : "message", "weather"};
        int at = Math.min(m.sel, WEATHER);
        preview(c, 274, pictures[at], at == WEATHER ? city : "", on && (at != WEATHER || !city.isEmpty()));
        for (int i = 0; i < words[at].length; i++) text(c, words[at][i], TEXT, 289 + i * 21, 16, GREY, Paint.Align.LEFT, 198);
      } else if (m.screen == GUIDE) {
        title = "What it shows";
        for (int i = 0; i < 3; i++) {
          String[] g = PAGES[m.sel + i]; float y = 48 + i * 112;
          preview(c, y, g[0], g[0].equals("weather") ? "Zagreb" : "", true);
          text(c, g[1], TEXT, y + 20, 18, WHITE, Paint.Align.LEFT, 198);
          for (int j = 2; j < g.length; j++) text(c, g[j], TEXT, y + 44 + (j - 2) * 21, 16, GREY, Paint.Align.LEFT, 198);
        }
        text(c, (m.sel > 0 ? "\u25b2" : "") + (m.sel < PAGES.length - 3 ? " \u25bc" : ""), 304, H - 16, 15, TEAL, Paint.Align.RIGHT, 60);
        tap(0, 46, 320, H - 44, () -> { m.sel = (m.sel + 1) % (PAGES.length - 2); invalidate(); });
      } else if (m.screen == CITIES) {
        title = "Weather"; Front f = m.front; int n = f.places.size();
        for (int i = 0; i < m.count(); i++) {
          float y = 46 + i * 56; int at = i;
          String first = i < n && f.places.get(i).equals(f.place) ? "Shows first" : "", in = i < n ? f.where.get(i) : "";
          if (i == n) row(c, i, y, "Add a city", "Up to three", 270);
          else row(c, i, y, Front.name(f.places.get(i)), in.isEmpty() || first.isEmpty() ? in + first : first + ", " + in, 270);
          tap(0, y, 320, y + 56, () -> m.city(at));
        }
        if (m.sel < n) right = "Remove";
        note(c, 46 + m.count() * 56 + 34, "OK: this city shows first. The", "others are the pages after it.");
      } else if (m.screen == CITY) {
        title = search("Type your city"); left = m.typed.isEmpty() ? "Back" : "Delete";
        if (m.typed.trim().length() < 2) note(c, 80, "Type its first letters, as in an old", "text message: 6 is M, 6 twice is N.", "", "open-meteo.com does the search. It", "gets the letters you type, and for", "the forecast where the city is.", "Nothing else about you.");
        else if (m.looking) { turns = true; text(c, "Searching...", 16, 80, 17, GREY, Paint.Align.LEFT, 250); }
        else if (m.lost) note(c, 80, "Could not search. Is there internet?");
        else if (m.found.isEmpty()) note(c, 80, "Nothing found.");
        for (int end = scroll(m.found.size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i;
          row(c, i, y, m.found.get(i)[1], m.found.get(i)[2], 270);
          tap(0, y, 320, y + 56, () -> m.pick(at));
        }
      } else if (m.screen == BATTERY) {
        title = "Battery";
        postInvalidateDelayed(2000); // live numbers
        String st = Events.read(new File(Events.batteryDir, "status"));
        boolean charging = st.equals("Charging") || st.equals("Full");
        text(c, Events.read(new File(Events.batteryDir, "capacity")) + " %", 16, 86, 34, WHITE, Paint.Align.LEFT, 140);
        text(c, st.equals("Full") ? "Full" : charging ? "Charging " + m.charge() : "Using " + m.milliamps() + " mA now", 304, 70, 18, GREY, Paint.Align.RIGHT, 160);
        int temp = m.temperature();
        // Batteries like 15 to 35 °C; from about 45 °C on, heat wears them out faster.
        if (temp > -50) text(c, "Battery " + temp + " °C" + (temp >= 45 ? ", hot" : ""), 304, 94, 18, temp >= 45 ? 0xffe0786f : GREY, Paint.Align.RIGHT, 160);
        if (!helper) {
          note(c, 130, "To see how long the battery lasts", "and what uses it, install the", "helper. Press OK.");
          tap(0, 46, 320, H - 44, () -> m.helperPage(BATTERY));
        } else {
          m.ask();
          Map<String, Integer> v = m.batteryStats();
          int since = v.getOrDefault("since", 0);
          if (charging) note(c, 130, "When you unplug the charger, this", "page will show how long the battery", "lasts and what uses it.");
          else if (since < 600) note(c, 130, "How long the battery lasts and what", "uses it will show here in 10 minutes.");
          else {
            int used = Math.max(0, v.getOrDefault("used", 0)), awake = v.getOrDefault("awake", 0), sleeps = v.getOrDefault("sleeps", 0);
            String[] names = {"wifi", "mobile", "battery", "alarm", "other"}, words = {"Wi-Fi", "Mobile network", "Battery check", "Alarms", "Other things"};
            int all = 0, top = 0;
            for (int i = 0; i < 5; i++) { int n = v.getOrDefault(names[i], 0); all += n; if (n > v.getOrDefault(names[top], 0)) top = i; }
            String lasts = "Not known yet"; // needs an hour and 2 % used
            if (used >= 2 && since >= 3600) {
              float life = 100 / (used * 3600f / since);
              lasts = life >= 48 ? String.format(Locale.US, "%.1f days", life / 24) : Math.round(life) + " hours";
            }
            text(c, "Since unplugged", 16, 136, 15, TEAL, Paint.Align.LEFT, 290);
            table(c, 164,
              "Time", duration(since),
              "Battery used", used + " %",
              "Full battery lasts", lasts,
              "Sleeping", Math.max(0, 100 - Math.round(awake * 100f / since)) + " % of the time",
              "Wake-ups", Math.round(sleeps * 3600f / since) + " an hour", // real ones: each sleep ends in one
              "Mostly from", all > 0 ? words[top] : "–");
          }
        }
      } else if (m.screen == TWEAKS) {
        title = "Tweaks";
        if (!helper) {
          note(c, 80, "Tweaks need the helper, because", "they change settings on the Sailfish", "side of the phone.", "", "Press OK to install it.");
          tap(0, 46, 320, H - 44, () -> m.helperPage(TWEAKS));
        } else {
          int keys = m.keypad();
          boolean dims = !m.keypadSwitch().isEmpty();
          option(c, 0, 46, 44, "Keypad light", dims ? Main.KEYPAD_NAMES[keys] : "–");
          int snd = m.sound();
          option(c, 1, 90, 44, "Sound out", Main.SOUND_NAMES[snd]);
          String w = m.wifi();
          boolean off = "off".equals(w);
          option(c, 2, 134, 44, "IPv6 on Wi-Fi", off ? "Off" : "On");
          boolean blue = m.blue();
          option(c, 3, 178, 44, "Blue light", blue ? "On" : "Off");
          waits = !w.isEmpty() && !w.equals(m.wifiDone()) || m.blueFile().exists() && !(blue ? "on" : "off").equals(m.blueDone())
            || dims && m.keypadWaits() || m.soundFile().exists() && !Main.SOUND[snd].equals(m.soundDone());
          if (m.sel == 0) {
            if (!dims) note(c, 248, "This needs the newest helper:", "choose Helper in the menu and press", "Update.");
            else if (m.keypadDone().startsWith("no")) note(c, 248, "This version of Sailfish OS lets the", "keys only be off or full.");
            else if (keys == 0) note(c, 248, "The keys stay dark.", "", "Left, right: how bright they are.");
            else note(c, 248, "How bright the keys are when they", "light up. The phone itself only", "knows on and off.", "",
              "When they light up is up to the phone:", "Settings, Keypad.");
            postInvalidateDelayed(1000); // follows the phone
          } else if (m.sel == 1) {
            String now = m.soundNow();
            String goes = now.isEmpty() ? "" : "Sound goes to: " + now;
            if (snd == 2 && m.noBluetooth()) note(c, 248, goes, "",
              "No Bluetooth device ready for sound.", "Connect it in the phone's Bluetooth", "settings. If it is connected there,", "disconnect it and connect it again.");
            else note(c, 248, goes, "",
              "Stuck on the speaker, or on a", "Bluetooth device that is gone?", "Pick where it should go, then set", "it back to Auto.");
            postInvalidateDelayed(1000); // follows the phone
          }
          else if (m.sel == 2) note(c, 248, "Some home routers wake the phone", "every few seconds over IPv6. Off", "saves battery then: on one phone", "standby went from 3.5 to 5 days.",
            "Wi-Fi still works, over IPv4.", "Mobile data is not changed.");
          else note(c, 248, "The phone's own blue light for chats.", "The helper turns it off, so it does", "not mix with your colours in Lights.",
            "On: the phone blinks blue as well.", "Blue is still yours to pick for", "any app in Notifications.");
        }
      } else if (m.screen == UPDATES) {
        title = "Updates"; right = m.updates() ? "Check now" : "";
        option(c, 0, 46, 56, "Updates", m.updates() ? "On" : "Off");
        boolean busy = m.updates() && m.busy();
        List<String[]> dl = busy ? new ArrayList<>() : m.downloads();
        float y = 102;
        for (int i = 0; i < dl.size(); i++, y += 56) {
          int at = i;
          row(c, i + 1, y, dl.get(i)[0], dl.get(i)[2], 270);
          tap(0, y, 320, y + 56, () -> m.get(at));
        }
        List<String> lines = new ArrayList<>();
        if (m.updates()) {
          if (busy) {
            turns = true;
            text(c, "Checking...", 16, y + 34, 17, GREY, Paint.Align.LEFT, 250);
          } else if (!dl.isEmpty()) lines.add("Then tap the file to install it.");
          else if (!m.latest().isEmpty()) lines.add("Up to date.");
          else if (m.up().getBoolean("failed", false)) lines.add("Could not check. Is there internet?");
          lines.add("");
        }
        if (dl.isEmpty()) lines.addAll(Arrays.asList("Off: Lights does not look for them.", "", "On: once a day, when you open Lights,", "it asks GitHub for the newest version.", "Nothing about you is sent."));
        note(c, y + 34, lines.toArray(new String[0]));
      } else if (m.locked()) {
        note(c, 80, "To light up when a message comes,", "Lights has to see notifications.", "", "Press OK and turn on Lights", "in the list.");
        tap(0, 46, 320, H - 44, m::ok);
      } else if (m.screen == HOME) {
        right = "Quiet hours";
        for (int end = scroll(m.apps.size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i; String pkg = m.apps.get(i)[0];
          tap(0, y, 320, y + 56, () -> m.open(at));
          if (pkg.equals(ADD_ROW)) { row(c, i, y, "Add to list", m.more.size() + " not in the list", 270); continue; }
          if (pkg.equals(HELPER_ROW)) { row(c, i, y, "Calls, SMS, charging", "Install the helper", 270); continue; }
          Rule r = Rule.load(m, pkg);
          boolean person = Rule.isPerson(pkg); // under their app, a step in
          row(c, i, y, person ? 56 : 36, m.apps.get(i)[1], r.summary(pkg), person ? 176 : 196);
          for (int k = 0; k < 5; k++) { p.setColor(r.has(k) ? COLORS[k] : UNLIT); if (r.has(k) && !r.on) p.setAlpha(90); c.drawCircle(248 + k * 13, y + 28, 4, p); }
        }
      } else if (m.screen == HELPER && helper) {
        title = "Helper";
        String hv = m.helperVersion(); boolean behind = m.helperBehind();
        if (behind) { right = "Update"; postInvalidateDelayed(1000); } // notices when it is done
        note(c, 80, "The helper" + (hv.contains(".") ? " " + hv : "") + " is installed.", "", "Calls, Missed call, SMS, Charging,", "Battery full and Battery low are", "at the top of Notifications.", "", "The phone's own blue light is " + (m.blue() ? "on." : "off."), m.blue() ? "" : "Want it back? Tweaks, Blue light.", "",
          behind ? "It is older than Lights. Press Update," : "New versions: see Updates in the", behind ? "then tap the file to install it." : "menu. One file updates both.");
        tap(0, 46, 320, H - 44, m::ok);
      } else if (m.screen == HELPER) {
        title = "Helper"; right = "Download";
        postInvalidateDelayed(1000); // notices when the helper is installed
        if (m.fetched) note(c, 70, "The white page stays empty. That is", "normal: close it, the file is on the", "phone in a moment.", "",
          "1. Open Files, then Downloads.", "2. Tap lights-helper.rpm and install", "    it. If there are more, any will do.", "3. Come back here.", "",
          "If the phone refuses, allow", "Untrusted software in Settings.", "Download gets the file once more.");
        else note(c, 70, "The helper adds calls, SMS and", "charging, runs as root, and turns off", "the blue light (back on in Tweaks).", "",
          "1. Press Download. A white browser", "    page opens and stays empty: that is", "    normal, the file is downloading.",
          "2. Open Files, then Downloads, and", "    tap lights-helper.rpm.", "3. Install it and come back here.", "",
          "Needs internet and Untrusted", "software allowed in Settings. Front", "screen, Battery, Tweaks need it too.");
        tap(0, 46, 320, H - 44, m::download);
      } else if (m.screen == ADD) {
        title = "Add to list";
        if (m.more.isEmpty()) note(c, 80, "Everything is already in the list.");
        for (int end = scroll(m.more.size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i;
          row(c, i, y, m.more.get(i)[1], m.more.get(i)[2], 270);
          tap(0, y, 320, y + 56, () -> m.add(at));
        }
      } else if (m.screen == PEOPLE) {
        title = search("Type a name to search"); left = m.typed.isEmpty() ? "Back" : "Delete";
        if (!m.typed.isEmpty()) { if (m.chats.isEmpty()) note(c, 80, "Nobody found."); }
        else if (!Contacts.allowed(m)) { if (m.chats.isEmpty()) note(c, 80, "To choose from your contacts,", "Lights has to see them.", "", "Go back, choose Add a person", "again and allow contacts.", "", "If it no longer asks, allow them", "for Lights in Android settings."); }
        else if (m.chats.isEmpty()) note(c, 80, "No contacts with a number.");
        for (int end = scroll(m.chats.size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i;
          row(c, i, y, m.chats.get(i)[1], m.chats.get(i)[2], 270);
          tap(0, y, 320, y + 56, () -> m.addPerson(at));
        }
      } else if (m.screen == EDIT) {
        boolean test = "test".equals(Player.key);
        title = m.apps.get(m.app)[1]; right = test ? "Stop" : "Test";
        for (int i = 0; i < 5; i++) {
          float x = 44 + i * 58; int at = i; boolean lit = m.rule.has(i), here = m.sel == 0 && m.lamp == i;
          // Every light keeps its own colour: faint when off, full when on or under the cursor.
          float a = test ? .18f + .82f * m.rule.glow(i, SystemClock.elapsedRealtime() - Player.start) : lit || here ? 1 : .3f;
          p.setColor(COLORS[i]); p.setAlpha(Math.round(255 * a));
          c.drawCircle(x, 76, 16, p);
          if (lit) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(0xff101315);
            c.drawLine(x - 6, 76, x - 2, 81, p); c.drawLine(x - 2, 81, x + 7, 71, p); p.setStyle(Paint.Style.FILL);
          }
          if (here) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(WHITE); c.drawCircle(x, 76, 21, p); p.setStyle(Paint.Style.FILL); }
          text(c, NAMES[i], x, 116, 14, lit || here ? WHITE : GREY, Paint.Align.CENTER, 58);
          tap(x - 29, 48, x + 29, 128, () -> m.toggle(at));
        }
        boolean people = m.hasPeople(); int h = people ? 32 : 41, last = 134 + (people ? 6 : 5) * h;
        int[] v = {m.rule.on ? 1 : 0, m.rule.mode, m.rule.time, m.rule.speed, m.rule.level};
        for (int i = 0; i < 5; i++) option(c, i + 1, 134 + i * h, h, FIELDS[i], i == 2 ? Rule.time(v[2], m.apps.get(m.app)[0]) : VALUES[i][v[i]]);
        if (people) {
          if (m.sel == 6) selected(c, 134 + 5 * h, h);
          text(c, "Add a person", 16, 134 + 5.5f * h + 7, 20, WHITE, Paint.Align.LEFT, 270);
          arrow(c, 298, 134 + 5.5f * h, 1, m.sel == 6 ? WHITE : GREY);
          tap(0, 134 + 5 * h, 320, last, m::choose);
        }
        if (m.sel == m.removeRow()) selected(c, last, h);
        text(c, "Remove from list", 16, last + h / 2f + 7, 20, WHITE, Paint.Align.LEFT, 290);
        tap(0, last, 320, last + h, m::remove);
        if (test) postInvalidateDelayed(50);
        if (!Player.reachable()) title = "Lights can't be reached";
      } else {
        SharedPreferences s = Rule.prefs(m);
        title = "Quiet hours";
        option(c, 0, 46, 56, "Quiet hours", s.getBoolean("quiet", true) ? "On" : "Off");
        option(c, 1, 102, 56, "From", String.format("%02d:00", s.getInt("from", 23)));
        option(c, 2, 158, 56, "To", String.format("%02d:00", s.getInt("to", 7)));
        if (Front.load(m).on) note(c, 248, "Lights stay off during quiet hours,", "and a new message does not light", "the front screen. Calls still do.");
        else note(c, 248, "Lights stay off during quiet hours.", "Messages still arrive as usual.");
      }
      turns |= slow(waits);
      if (turns) spinner(c);
      text(c, title, 16, 30, 18, TEAL, Paint.Align.LEFT, turns ? 256 : 288);
      text(c, left, 16, H - 16, 17, TEAL, Paint.Align.LEFT, 120);
      text(c, right, 304, H - 16, 17, TEAL, Paint.Align.RIGHT, 120);
      tap(0, H - 44, 160, H, m::back); tap(160, H - 44, 320, H, m::action);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() != MotionEvent.ACTION_UP) return true;
      float d = getWidth() / 320f;
      for (Object[] t : new ArrayList<>(taps)) if (((RectF) t[0]).contains(e.getX() / d, e.getY() / d)) { ((Runnable) t[1]).run(); break; }
      return true;
    }
  }
}
