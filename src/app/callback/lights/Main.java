package app.callback.lights;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import app.callback.lights.front.*;
import app.callback.lights.helper.*;
import app.callback.lights.people.*;
import app.callback.lights.player.Player;
import app.callback.lights.rules.*;
import app.callback.lights.ui.*;
import app.callback.lights.updates.*;
import java.io.File;
import java.util.*;

public class Main extends Activity {
  static final int HOME = 0, EDIT = 1, QUIET = 2, ADD = 3, PEOPLE = 4, HELPER = 5, MENU = 6, BATTERY = 7, TWEAKS = 8, UPDATES = 9, FRONT = 10, CITY = 11, GUIDE = 12, CITIES = 13;
  static final int WHITE = 0xffffffff, GREY = 0xffbababa, TEAL = 0xff8fcdd2, UNLIT = 0xff343a3d;
  static final int[] COLORS = {0xffc4605a, 0xffcb8850, 0xffcdb260, 0xff68a874, 0xff5a98bb};
  static final String[] NAMES = {"Red", "Orange", "Yellow", "Green", "Blue"};
  static final String[] FIELDS = {"Lights", "Mode", "Time", "Speed", "Brightness"};
  static final String[][] VALUES = {{"Off", "On"}, RuleLabels.MODES, RuleLabels.TIMES, RuleLabels.SPEEDS, RuleLabels.LEVELS};

  final List<Candidate> everyone = new ArrayList<>(), chats = new ArrayList<>(); // who can get lights of their own here, and those that match
  final KeypadTyping typing = new KeypadTyping();
  int screen = MENU, app, sel, top, lamp, helperFrom = MENU;
  Rule rule = new Rule();
  boolean allowed;
  Screen view;
  HelperFiles files;
  RuleStore rules;
  ContactBook contacts;
  Player player;
  FrontStatus frontStatus;
  WeatherRequest weather;
  Updates updates;
  Tweaks tweaks;
  BatteryMonitor battery;
  AppList list;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    files = new HelperFiles(this); rules = new RuleStore(this); contacts = new ContactBook(this); player = Player.get(this);
    frontStatus = new FrontStatus(this); weather = new WeatherRequest(files);
    updates = new Updates(this, files, () -> view.postInvalidate());
    tweaks = new Tweaks(files); battery = new BatteryMonitor(files); list = new AppList(this, files, rules);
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
    files.makeReportsFolder();
    // Without that access nobody may be reading the numbers of callers: they do not stay behind.
    if (!allowed) files.deletePhoneNumbers();
    updates.checkDaily();
    view.invalidate();
  }

  /** Only the notification part needs notification access. */
  boolean locked() { return !allowed && screen != MENU && screen != BATTERY && screen != TWEAKS && screen != HELPER && screen != UPDATES && screen != FRONT && screen != CITY && screen != CITIES && screen != GUIDE; }

  /** Left and right on a Tweaks row. */
  void tweak(int d) {
    if (sel == 0 && !tweaks.canDimKeypad()) return;
    int keys = Tweaks.KEYPAD_NAMES.length, sounds = Tweaks.SOUND_NAMES.length;
    saved(sel == 0 ? tweaks.setKeypadLight((tweaks.keypadLight() + d + keys) % keys)
      : sel == 1 ? tweaks.setSound((tweaks.sound() + d + sounds) % sounds)
      : sel == 2 ? tweaks.setWifiIpv6(!tweaks.isWifiIpv6On())
      : tweaks.setBlueLight(!tweaks.isBlueLightOn()));
  }

  // ---- front screen: what is chosen here the helper gives to the phone's home screen ----

  FrontSettings front = new FrontSettings();
  static final int WEATHER = 5; // its row, the last one

  /** A helper before 2.0 knows nothing of it. */
  boolean frontReady() { return frontStatus.isSupported(); }

  void frontPage(int row) { front = FrontSettings.load(this); screen = FRONT; sel = row; view.invalidate(); }

  /** Left and right on a row; OK too, but on Weather that leads to the cities. */
  void tune(int i, int d) {
    if (i == 0) front.on = !front.on || frontStatus.isGivenUp(front);
    else if (i == 1) front.signalHidden = !front.signalHidden;
    else if (i == 2) front.myAppsOnly = !front.myAppsOnly;
    else if (i == 3) front.namesHidden = !front.namesHidden;
    else if (i == 4) front.messagesDark = !front.messagesDark;
    else if (front.city.isEmpty()) { cities(); return; }
    else front.turn(d);
    keep();
  }

  void keep() { saved(front.save(this)); }

  void saved(boolean ok) {
    if (!ok) android.widget.Toast.makeText(this, "Could not save", android.widget.Toast.LENGTH_LONG).show();
    view.invalidate();
  }

  /** While the weather is chosen here, the front screen starts with it when the phone is closed. The helper reads this. */
  boolean here;
  void show() {
    boolean now = here && front.on && !front.place.isEmpty() && (screen == FRONT && sel == WEATHER || screen == CITIES || screen == CITY);
    weather.update(now);
  }

  String frontSummary() {
    if (!files.isHelperInstalled()) return "Clock, music, messages. Needs the helper";
    if (!frontReady()) return "Clock, music, messages. Update the helper";
    FrontSettings f = FrontSettings.load(this);
    return f.on && frontStatus.needsNewerSystem(f) ? "Update Sailfish OS first" : f.on && !frontStatus.isGivenUp(f) ? "On" : "Off";
  }

  final List<FoundCity> found = new ArrayList<>();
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

  void search() { screen = CITY; typing.clear(); typed(); }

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
    String s = typing.text().trim();
    int now = ++asking;
    found.clear(); lost = false; looking = s.length() > 1;
    if (looking) view.postDelayed(() -> { if (now == asking && screen == CITY) new Thread(() -> {
      List<FoundCity> l = CitySearch.search(s);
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
    front.add(found.get(i).place, found.get(i).country); keep(); frontPage(WEATHER);
  }

  @Override protected void onPause() { super.onPause(); player.stop(Player.TEST); here = false; show(); }

  void loadApps() {
    list.load();
    if (screen == HOME) sel = Math.min(sel, list.rows().size() - 1);
  }

  // ---- what the keys do ----

  int count() { return screen == MENU ? ROWS.length : screen == FRONT ? (frontReady() ? WEATHER + 1 : 1) : screen == CITY ? found.size() : screen == CITIES ? Math.min(FrontSettings.MOST_PLACES, front.places.size() + 1) : screen == GUIDE ? PAGES.length - 2 : screen == UPDATES ? 1 + (updates.isBusy() ? 0 : updates.downloads().size()) : screen == BATTERY ? 1 : screen == TWEAKS ? (files.isHelperInstalled() ? 4 : 1) : screen == HOME ? list.rows().size() : screen == ADD ? list.unlisted().size() : screen == PEOPLE ? chats.size() : screen == QUIET ? 3 : removeRow() + 1; }

  /** On the page of an app, calls or SMS, row 6 leads to its people. */
  boolean hasPeople() { String k = list.rows().get(app).key; return !RuleKeys.isPerson(k) && (!k.startsWith("@") || k.equals(RuleKeys.CALL) || k.equals(RuleKeys.MISSED_CALL) || k.equals(RuleKeys.SMS)); }

  int removeRow() { return hasPeople() ? 7 : 6; }

  void people() {
    player.stop(Player.TEST);
    String pkg = list.rows().get(app).key;
    everyone.clear();
    Set<String> names = new HashSet<>();
    for (RuleOwner p : rules.people(pkg)) names.add(p.name);
    for (Map.Entry<String, String> e : RecentChats.all().entrySet()) {
      if (!RuleKeys.appOf(e.getKey()).equals(pkg) || rules.hasPerson(e.getKey()) || rules.hasPerson(RuleKeys.person(pkg, e.getValue()))) continue;
      everyone.add(0, new Candidate(e.getKey(), e.getValue(), "Wrote recently"));
      names.add(e.getValue());
    }
    // Messengers show a contact under the name it has in the contacts, so the name is enough.
    for (String n : contacts.names()) if (!names.contains(n)) everyone.add(new Candidate(RuleKeys.person(pkg, n), n, "Contact"));
    screen = PEOPLE; typing.clear(); typed();
  }

  /** What is typed has changed. */
  void typed() {
    sel = 0; top = 0; chats.clear();
    if (screen == CITY) look();
    else for (Candidate p : everyone) if (typing.isEmpty() || ContactMatch.nameMatches(p.name, typing.text())) chats.add(p);
    view.invalidate();
  }

  void press(int digit, long when) {
    typing.press(digit, when); typed();
    view.postInvalidateDelayed(KeypadTyping.NEXT_LETTER_MILLIS); // the cursor shows when the next letter can come
  }

  void erase() { typing.erase(); typed(); }

  /** To the next or previous first letter. */
  void letter(int d) {
    if (chats.isEmpty()) return;
    int n = chats.size(), i = sel;
    do i = (i + d + n) % n; while (i != sel && initial(i).equals(initial(sel)));
    if (d < 0) while (i > 0 && initial(i - 1).equals(initial(i))) i--;
    sel = i; view.invalidate();
  }

  String initial(int i) { Candidate p = chats.get(i); return p.reason + p.name.substring(0, p.name.offsetByCodePoints(0, 1)).toUpperCase(); }

  void choose() {
    if (!contacts.isAllowed()) requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 1);
    people();
  }

  @Override public void onRequestPermissionsResult(int code, String[] what, int[] said) { if (screen == PEOPLE) people(); }

  /** A person starts with the lights of the app, ready to be changed. */
  void addPerson(int i) {
    if (i >= chats.size()) return;
    String key = chats.get(i).key;
    Rule r = rules.load(list.rows().get(app).key);
    r.on = true; rules.save(key, r);
    rules.savePerson(key, chats.get(i).name);
    home(key); open(sel);
  }

  void home(String pkg) {
    screen = HOME; sel = 0; loadApps();
    for (int i = 0; i < list.rows().size(); i++) if (list.rows().get(i).key.equals(pkg)) sel = i;
    view.invalidate();
  }

  void add(int i) {
    if (i >= list.unlisted().size()) return;
    String pkg = list.unlisted().get(i).key;
    rules.setListed(pkg, true); charging(pkg); home(pkg);
  }

  void remove() {
    player.stop(Player.TEST);
    int at = app;
    String key = list.rows().get(app).key;
    if (RuleKeys.isPerson(key)) { rules.removePerson(key); home(RuleKeys.appOf(key)); return; }
    rules.setListed(list.rows().get(app).key, false); charging(list.rows().get(app).key); home(""); sel = Math.min(at, list.rows().size() - 1);
  }

  void open(int i) {
    if (list.rows().get(i).key.equals(AppList.ADD_ROW)) { screen = ADD; sel = 0; view.invalidate(); return; }
    if (list.rows().get(i).key.equals(AppList.HELPER_ROW)) { helperPage(HOME); return; }
    app = i; rule = rules.load(list.rows().get(i).key); screen = EDIT; sel = 0; lamp = rule.lamps == 0 ? 0 : Integer.numberOfTrailingZeros(rule.lamps); view.invalidate(); }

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
    player.stop(Player.TEST);
    if (screen == MENU) { finish(); return; }
    if (screen == HOME || screen == FRONT || screen == BATTERY || screen == TWEAKS || screen == UPDATES || screen == HELPER && helperFrom == MENU) { menu(screen); return; }
    if (screen == GUIDE) { frontPage(0); return; }
    if (screen == HELPER && helperFrom == FRONT) { frontPage(0); return; }
    if (screen == HELPER && (helperFrom == BATTERY || helperFrom == TWEAKS)) { screen = helperFrom; sel = 0; view.invalidate(); return; }
    if ((screen == PEOPLE || screen == CITY) && !typing.isEmpty()) { erase(); return; }
    if (screen == CITY) { asking++; if (front.places.isEmpty()) frontPage(WEATHER); else { cities(); sel = front.places.size(); } return; }
    if (screen == CITIES) { frontPage(WEATHER); return; }
    if (screen == PEOPLE) { open(app); sel = 6; return; }
    home(screen == EDIT ? list.rows().get(app).key : screen == ADD ? AppList.ADD_ROW : screen == HELPER && !files.isHelperInstalled() ? AppList.HELPER_ROW : "");
  }

  void action() {
    if (screen == FRONT) { guide(); return; }
    if (screen == CITIES) { removeCity(sel); return; }
    if (locked()) return;
    if (screen == HELPER) { if (!files.isHelperInstalled() || updates.isHelperBehindApp()) download(); }
    else if (screen == UPDATES) updates.checkNow();
    else if (screen == HOME) { screen = QUIET; sel = 0; }
    else if (screen == EDIT) { if (player.isPlaying(Player.TEST)) player.stop(Player.TEST); else player.play(rule, Player.TEST); }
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
    else if (screen == BATTERY) { if (!files.isHelperInstalled()) helperPage(BATTERY); }
    else if (screen == TWEAKS) { if (files.isHelperInstalled()) tweak(1); else helperPage(TWEAKS); }
    else if (screen == UPDATES) { if (sel == 0) switchUpdates(); else get(sel - 1); }
    else if (screen == HOME) open(sel);
    else if (screen == HELPER) { if (files.isHelperInstalled() && !updates.isHelperBehindApp()) home(RuleKeys.CALL); else download(); }
    else if (screen == ADD) add(sel);
    else if (screen == EDIT && sel == 0) toggle(lamp);
    else if (screen == PEOPLE) addPerson(sel);
    else if (screen == EDIT && sel == removeRow()) remove();
    else if (screen == EDIT && sel == 6) choose();
    else change(1);
  }

  void switchUpdates() { updates.setOn(!updates.isOn()); view.invalidate(); }

  /** The phone hands the link to the Sailfish browser, which saves the file in Downloads. */
  /** Download was pressed: from then on the page says where the file is. */
  boolean fetched;
  void download() { fetched = true; open(Updates.HELPER_LINK); }

  void get(int i) { List<Download> d = updates.downloads(); if (i < d.size()) open(d.get(i).link); }

  void open(String url) {
    try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
    catch (ActivityNotFoundException e) { android.widget.Toast.makeText(this, "No browser found", android.widget.Toast.LENGTH_LONG).show(); }
  }

  void toggle(int i) { lamp = i; sel = 0; rule.lamps ^= 1 << i; saved(); }

  void saved() { player.stop(Player.TEST); rules.save(list.rows().get(app).key, rule); charging(list.rows().get(app).key); view.invalidate(); }

  /** Charging may be lit right now: let it follow the change. */
  void charging(String pkg) { HelperEvents.get(this).ruleChanged(pkg); }

  void change(int d) {
    if (screen == PEOPLE) { letter(d); return; }
    if (screen == TWEAKS) { if (files.isHelperInstalled()) tweak(d); return; }
    if (screen == FRONT) { if (frontReady()) tune(sel, d); return; }
    if (screen == BATTERY || screen == CITY || screen == CITIES || screen == GUIDE) return;
    if (screen == UPDATES) { if (sel == 0) switchUpdates(); return; }
    if (screen == MENU || screen == HELPER || screen == HOME || screen == ADD || screen == EDIT && sel >= 6) return;
    if (screen == QUIET) {
      QuietHours q = new QuietHours(this);
      if (sel == 0) q.setOn(!q.isOn());
      else if (sel == 1) q.setFromHour((q.fromHour() + d + 24) % 24);
      else q.setToHour((q.toHour() + d + 24) % 24);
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
      if (Character.isLetterOrDigit(ch)) { if (first) { typing.append((char) ch); typed(); } return true; }
      if (k == KeyEvent.KEYCODE_DEL) { if (down && !typing.isEmpty()) erase(); return true; }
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

  static String duration(int s) { int h = s / 3600, m = s / 60 % 60; return h > 0 ? h + " h " + m + " min" : m + " min"; }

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
      return m.typing.isEmpty() ? hint : "Search: " + m.typing.text().substring(0, 1).toUpperCase() + m.typing.text().substring(1) + (m.typing.isLetterOpen(SystemClock.uptimeMillis()) ? "" : "|");
    }

    @Override protected void onDraw(Canvas c) {
      float d = getWidth() / 320f;
      H = getHeight() / d; c.scale(d, d); c.drawColor(0xff101315); taps.clear();
      String title = "Notifications", left = "Back", right = "";
      boolean helper = m.files.isHelperInstalled(), waits = false, turns = false; // waits for the helper, for the internet
      m.show();
      if (m.screen == MENU) {
        title = "Lights"; left = "Exit";
        String[][] rows = {
          {"Front screen", m.frontSummary()},
          {"Notifications", m.allowed ? "Colours for each app" : "Needs notification access"},
          {"Tweaks", helper ? "Keypad backlight and more" : "Keypad backlight. Needs the helper"},
          {"Battery", Battery.capacity() + " %, " + (Battery.status().equals("Charging") ? "charging " + Battery.chargingSpeed() : "using " + Battery.milliamps() + " mA")},
          {"Helper", helper ? (m.updates.isHelperBehindApp() ? "Older than Lights. Update it" : "Installed") : "Calls, SMS, charging. Not installed"},
          {"Updates", m.updates.summary()}};
        for (int i = 0; i < 6; i++) { float y = 46 + i * 56; int at = i; row(c, i, y, rows[i][0], rows[i][1], i == 5 ? 200 : 270); tap(0, y, 320, y + 56, () -> m.openMenu(at)); }
        text(c, "Version " + m.updates.appVersion(), 304, 46 + 5 * 56 + 44, 15, m.sel == 5 ? 0xffd9eef0 : GREY, Paint.Align.RIGHT, 90); // on the Updates row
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
        FrontSettings f = m.front;
        String city = FrontSettings.nameOf(f.place);
        boolean old = f.on && m.frontStatus.needsNewerSystem(f), failed = m.frontStatus.isGivenUp(f), on = f.on && !failed;
        waits = m.frontStatus.isWaiting(f);
        String[][] rows = {{"Front screen", on ? "On" : "Off"}, {"Signal, Wi-Fi", f.signalHidden ? "Hidden" : "Shown"}, {"Apps", f.myAppsOnly ? "My apps" : "All"}, {"Names", f.namesHidden ? "Hidden" : "Shown"},
          {"New message", f.messagesDark ? "Stays dark" : "Lights up"}, {"Weather", city.isEmpty() ? "Off" : city}};
        for (int i = 0; i < rows.length; i++) option(c, i, 42 + i * 37, 37, rows[i][0], rows[i][1]);
        String[][] words = {
          old ? new String[]{"Update Sailfish OS first:", "Settings, System, Sailfish", "OS updates. Yours is too old", "to show this. Then turn it", "on here again."}
            : failed ? new String[]{"It turned itself off: the", "phone's home screen had", "trouble with it. Turn it on", "to try once more."}
            : on ? new String[]{"Clock, messages, calls,", "alarm, music and charging", "are all on. Weather needs", "a city. Help shows them", "all, and what the keys do."}
            : new String[]{"Clock, messages, calls,", "alarm, music, weather and", "charging in retro dots.", "Off: the phone's own screen.", "Help shows how it works."},
          m.updates.isHelperBehindApp() ? new String[]{"This needs the newest", "helper: choose Helper in", "the menu and press Update."}
            : new String[]{"Shown: the mobile signal,", "LTE or 3G, and Wi-Fi above", "the clock.", "Hidden: only the date, time", "and battery."},
          {"All: every app shows.", "My apps: only those with", "lights on in Notifications,", "so no news you don't need.", "Calls always show."},
          {"Shown: who wrote.", "Hidden: only the app and", "how many, so nobody", "reads names from your", "closed phone."},
          {"Lights up: the closed phone", "shows it for ten seconds, but", "not in quiet hours.", "Stays dark: you see it when", "you press a volume key."},
          f.places.isEmpty() ? new String[]{"Press OK to pick your city.", "The forecast is from", "open-meteo.com, once an", "hour at most.", "Off: nothing is asked."}
            : city.isEmpty() ? new String[]{"Off: nothing is asked.", "Left, right: your cities.", "OK: add or remove one."}
            : new String[]{"Left, right: your cities, or", "Off. OK: add or remove one.", on ? "Close the phone now and" : "Turn on the front screen", on ? "this city shows first." : "above to see it there.", "From open-meteo.com."}};
        String clock = f.signalHidden ? "plain" : "clock";
        String[] pictures = {clock, clock, f.myAppsOnly ? "message" : "news", f.namesHidden ? "hidden" : "message", f.messagesDark ? null : f.namesHidden ? "hidden" : "message", "weather"};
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
        title = "Weather"; FrontSettings f = m.front; int n = f.places.size();
        for (int i = 0; i < m.count(); i++) {
          float y = 46 + i * 56; int at = i;
          String first = i < n && f.places.get(i).equals(f.place) ? "Shows first" : "", in = i < n ? f.countries.get(i) : "";
          if (i == n) row(c, i, y, "Add a city", "Up to three", 270);
          else row(c, i, y, FrontSettings.nameOf(f.places.get(i)), in.isEmpty() || first.isEmpty() ? in + first : first + ", " + in, 270);
          tap(0, y, 320, y + 56, () -> m.city(at));
        }
        if (m.sel < n) right = "Remove";
        note(c, 46 + m.count() * 56 + 34, "OK: this city shows first. The", "others are the pages after it.");
      } else if (m.screen == CITY) {
        title = search("Type your city"); left = m.typing.isEmpty() ? "Back" : "Delete";
        if (m.typing.text().trim().length() < 2) note(c, 80, "Type its first letters, as in an old", "text message: 6 is M, 6 twice is N.", "", "open-meteo.com does the search. It", "gets the letters you type, and for", "the forecast where the city is.", "Nothing else about you.");
        else if (m.looking) { turns = true; text(c, "Searching...", 16, 80, 17, GREY, Paint.Align.LEFT, 250); }
        else if (m.lost) note(c, 80, "Could not search. Is there internet?");
        else if (m.found.isEmpty()) note(c, 80, "Nothing found.");
        for (int end = scroll(m.found.size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i;
          row(c, i, y, m.found.get(i).name, m.found.get(i).country, 270);
          tap(0, y, 320, y + 56, () -> m.pick(at));
        }
      } else if (m.screen == BATTERY) {
        title = "Battery";
        postInvalidateDelayed(2000); // live numbers
        String st = Battery.status();
        boolean charging = st.equals("Charging") || st.equals("Full");
        text(c, Battery.capacity() + " %", 16, 86, 34, WHITE, Paint.Align.LEFT, 140);
        text(c, st.equals("Full") ? "Full" : charging ? "Charging " + Battery.chargingSpeed() : "Using " + Battery.milliamps() + " mA now", 304, 70, 18, GREY, Paint.Align.RIGHT, 160);
        int temp = Battery.temperature();
        // Batteries like 15 to 35 °C; from about 45 °C on, heat wears them out faster.
        if (temp > -50) text(c, "Battery " + temp + " °C" + (temp >= 45 ? ", hot" : ""), 304, 94, 18, temp >= 45 ? 0xffe0786f : GREY, Paint.Align.RIGHT, 160);
        if (!helper) {
          note(c, 130, "To see how long the battery lasts", "and what uses it, install the", "helper. Press OK.");
          tap(0, 46, 320, H - 44, () -> m.helperPage(BATTERY));
        } else {
          m.battery.requestStats();
          BatteryStats v = m.battery.stats();
          if (charging) note(c, 130, "When you unplug the charger, this", "page will show how long the battery", "lasts and what uses it.");
          else if (!v.isEnough()) note(c, 130, "How long the battery lasts and what", "uses it will show here in 10 minutes.");
          else {
            text(c, "Since unplugged", 16, 136, 15, TEAL, Paint.Align.LEFT, 290);
            table(c, 164,
              "Time", duration(v.secondsUnplugged()),
              "Battery used", v.percentUsed() + " %",
              "Full battery lasts", v.fullBatteryLasts(),
              "Sleeping", v.percentAsleep() + " % of the time",
              "Wake-ups", v.wakeUpsPerHour() + " an hour", // real ones: each sleep ends in one
              "Mostly from", v.mainWakeReason());
          }
        }
      } else if (m.screen == TWEAKS) {
        title = "Tweaks";
        if (!helper) {
          note(c, 80, "Tweaks need the helper, because", "they change settings on the Sailfish", "side of the phone.", "", "Press OK to install it.");
          tap(0, 46, 320, H - 44, () -> m.helperPage(TWEAKS));
        } else {
          int keys = m.tweaks.keypadLight();
          boolean dims = m.tweaks.canDimKeypad();
          option(c, 0, 46, 44, "Keypad light", dims ? Tweaks.KEYPAD_NAMES[keys] : "–");
          int snd = m.tweaks.sound();
          option(c, 1, 90, 44, "Sound out", Tweaks.SOUND_NAMES[snd]);
          boolean off = !m.tweaks.isWifiIpv6On();
          option(c, 2, 134, 44, "IPv6 on Wi-Fi", off ? "Off" : "On");
          boolean blue = m.tweaks.isBlueLightOn();
          option(c, 3, 178, 44, "Blue light", blue ? "On" : "Off");
          waits = m.tweaks.isWaiting();
          if (m.sel == 0) {
            if (!dims) note(c, 248, "This needs the newest helper:", "choose Helper in the menu and press", "Update.");
            else if (m.tweaks.isKeypadOnlyOnOrOff()) note(c, 248, "This version of Sailfish OS lets the", "keys only be off or full.");
            else if (keys == 0) note(c, 248, "The keys stay dark.", "", "Left, right: how bright they are.");
            else note(c, 248, "How bright the keys are when they", "light up. The phone itself only", "knows on and off.", "",
              "When they light up is up to the phone:", "Settings, Keypad.");
            postInvalidateDelayed(1000); // follows the phone
          } else if (m.sel == 1) {
            String now = m.tweaks.soundRoute();
            String goes = now.isEmpty() ? "" : "Sound goes to: " + now;
            if (snd == 2 && m.tweaks.isBluetoothMissing()) note(c, 248, goes, "",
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
        title = "Updates"; right = m.updates.isOn() ? "Check now" : "";
        option(c, 0, 46, 56, "Updates", m.updates.isOn() ? "On" : "Off");
        boolean busy = m.updates.isOn() && m.updates.isBusy();
        List<Download> dl = busy ? new ArrayList<>() : m.updates.downloads();
        float y = 102;
        for (int i = 0; i < dl.size(); i++, y += 56) {
          int at = i;
          row(c, i + 1, y, dl.get(i).title, dl.get(i).hint, 270);
          tap(0, y, 320, y + 56, () -> m.get(at));
        }
        List<String> lines = new ArrayList<>();
        if (m.updates.isOn()) {
          if (busy) {
            turns = true;
            text(c, "Checking...", 16, y + 34, 17, GREY, Paint.Align.LEFT, 250);
          } else if (!dl.isEmpty()) lines.add("Then tap the file to install it.");
          else if (m.updates.isLatestKnown()) lines.add("Up to date.");
          else if (m.updates.hasFailed()) lines.add("Could not check. Is there internet?");
          lines.add("");
        }
        if (dl.isEmpty()) lines.addAll(Arrays.asList("Off: Lights does not look for them.", "", "On: once a day, when you open Lights,", "it asks GitHub for the newest version.", "Nothing about you is sent."));
        note(c, y + 34, lines.toArray(new String[0]));
      } else if (m.locked()) {
        note(c, 80, "To light up when a message comes,", "Lights has to see notifications.", "", "Press OK and turn on Lights", "in the list.");
        tap(0, 46, 320, H - 44, m::ok);
      } else if (m.screen == HOME) {
        right = "Quiet hours";
        for (int end = scroll(m.list.rows().size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i; String pkg = m.list.rows().get(i).key;
          tap(0, y, 320, y + 56, () -> m.open(at));
          if (pkg.equals(AppList.ADD_ROW)) { row(c, i, y, "Add to list", m.list.unlisted().size() + " not in the list", 270); continue; }
          if (pkg.equals(AppList.HELPER_ROW)) { row(c, i, y, "Calls, SMS, charging", "Install the helper", 270); continue; }
          Rule r = m.rules.load(pkg);
          boolean person = RuleKeys.isPerson(pkg); // under their app, a step in
          row(c, i, y, person ? 56 : 36, m.list.rows().get(i).name, RuleLabels.summary(r, pkg), person ? 176 : 196);
          for (int k = 0; k < 5; k++) { p.setColor(r.has(k) ? COLORS[k] : UNLIT); if (r.has(k) && !r.on) p.setAlpha(90); c.drawCircle(248 + k * 13, y + 28, 4, p); }
        }
      } else if (m.screen == HELPER && helper) {
        title = "Helper";
        String hv = m.files.helperVersion(); boolean behind = m.updates.isHelperBehindApp();
        if (behind) { right = "Update"; postInvalidateDelayed(1000); } // notices when it is done
        note(c, 80, "The helper" + (hv.contains(".") ? " " + hv : "") + " is installed.", "", "Calls, Missed call, SMS, Charging,", "Battery full and Battery low are", "at the top of Notifications.", "", "The phone's own blue light is " + (m.tweaks.isBlueLightOn() ? "on." : "off."), m.tweaks.isBlueLightOn() ? "" : "Want it back? Tweaks, Blue light.", "",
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
        if (m.list.unlisted().isEmpty()) note(c, 80, "Everything is already in the list.");
        for (int end = scroll(m.list.unlisted().size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i;
          row(c, i, y, m.list.unlisted().get(i).name, m.list.unlisted().get(i).reason, 270);
          tap(0, y, 320, y + 56, () -> m.add(at));
        }
      } else if (m.screen == PEOPLE) {
        title = search("Type a name to search"); left = m.typing.isEmpty() ? "Back" : "Delete";
        if (!m.typing.isEmpty()) { if (m.chats.isEmpty()) note(c, 80, "Nobody found."); }
        else if (!m.contacts.isAllowed()) { if (m.chats.isEmpty()) note(c, 80, "To choose from your contacts,", "Lights has to see them.", "", "Go back, choose Add a person", "again and allow contacts.", "", "If it no longer asks, allow them", "for Lights in Android settings."); }
        else if (m.chats.isEmpty()) note(c, 80, "No contacts with a number.");
        for (int end = scroll(m.chats.size()), i = m.top; i < end; i++) {
          float y = 46 + (i - m.top) * 56; int at = i;
          row(c, i, y, m.chats.get(i).name, m.chats.get(i).reason, 270);
          tap(0, y, 320, y + 56, () -> m.addPerson(at));
        }
      } else if (m.screen == EDIT) {
        boolean test = m.player.isPlaying(Player.TEST);
        title = m.list.rows().get(m.app).name; right = test ? "Stop" : "Test";
        for (int i = 0; i < 5; i++) {
          float x = 44 + i * 58; int at = i; boolean lit = m.rule.has(i), here = m.sel == 0 && m.lamp == i;
          // Every light keeps its own colour: faint when off, full when on or under the cursor.
          float a = test ? .18f + .82f * m.rule.glow(i, m.player.elapsedMillis()) : lit || here ? 1 : .3f;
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
        for (int i = 0; i < 5; i++) option(c, i + 1, 134 + i * h, h, FIELDS[i], i == 2 ? RuleLabels.time(v[2], m.list.rows().get(m.app).key) : VALUES[i][v[i]]);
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
        if (!m.player.canReachLamps()) title = "Lights can't be reached";
      } else {
        QuietHours q = new QuietHours(m);
        title = "Quiet hours";
        option(c, 0, 46, 56, "Quiet hours", q.isOn() ? "On" : "Off");
        option(c, 1, 102, 56, "From", String.format("%02d:00", q.fromHour()));
        option(c, 2, 158, 56, "To", String.format("%02d:00", q.toHour()));
        if (FrontSettings.load(m).on) note(c, 248, "Lights stay off during quiet hours,", "and a new message does not light", "the front screen. Calls still do.");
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
