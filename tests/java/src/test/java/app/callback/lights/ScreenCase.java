package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Notification;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.After;
import org.junit.Before;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowToast;

/**
 * Lights from the outside, for the tests of its screens: keys and touches go in; the page, files, settings and
 * intents come out. Nothing here knows how the activity is built, only that its content is one view.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public abstract class ScreenCase {
  static final String VERSION = "2.5.0", OLDER = "2.4.0", NEWER = "2.6.0";
  static final String ZAGREB = "Zagreb|45.81|15.98", OSLO = "Oslo|59.91|10.75", BOSTON = "Boston|42.36|-71.06|F";
  static final String MAIL = "org.mail", CHAT = "com.whatsapp";

  @org.junit.Rule public final TestPhone phone = new TestPhone();
  final ScreenInternet internet = new ScreenInternet();
  ActivityController<Main> controller;
  Main main;
  private View page;
  private RecordingCanvas drawn;

  // ---- the phone before Lights opens ----

  @Before public final void prepare() {
    internet.start();
    // As on a phone that has been on for a while: the app compares with times that start at 0.
    after(3600_000);
    PackageInfo own = shadowOf(phone.context().getPackageManager())
      .getInternalMutablePackageInfo("app.callback.lights");
    own.versionName = VERSION; // so that a release does not change the golden files
    battery("71", "Discharging", "-123000");
  }

  @After public final void leave() {
    if (main != null) close();
    internet.stop();
  }

  void battery(String capacity, String status, String current) {
    phone.battery("capacity", capacity);
    phone.battery("status", status);
    phone.battery("current_now", current);
  }

  /** The helper is installed, in this version. From 2.0 on it says what the front screen does. */
  void helper(String version) {
    phone.helper("helper", version);
    if (!version.equals("1")) phone.helper("front", "off 0");
  }

  void access(boolean on) {
    Settings.Secure.putString(phone.context().getContentResolver(), "enabled_notification_listeners",
      on ? "x.y/.Z:app.callback.lights/app.callback.lights.Listener" : "x.y/.Z");
  }

  SharedPreferences lights() { return phone.context().getSharedPreferences("lights", 0); }
  SharedPreferences updates() { return phone.context().getSharedPreferences("updates", 0); }

  /** An app with an icon. asks: it wants to send notifications, as an app must say since Android 13. */
  void install(String pkg, String name, boolean system, boolean asks) {
    install(pkg, name, system, asks, 34);
  }

  void install(String pkg, String name, boolean system, boolean asks, int target) {
    PackageInfo p = new PackageInfo();
    p.packageName = pkg;
    p.requestedPermissions = asks
      ? new String[]{Manifest.permission.INTERNET, "android.permission.POST_NOTIFICATIONS"}
      : system ? null : new String[]{Manifest.permission.INTERNET};
    p.applicationInfo = new ApplicationInfo();
    p.applicationInfo.packageName = pkg;
    p.applicationInfo.nonLocalizedLabel = name;
    p.applicationInfo.targetSdkVersion = target;
    p.applicationInfo.flags = ApplicationInfo.FLAG_INSTALLED | (system ? ApplicationInfo.FLAG_SYSTEM : 0);
    ActivityInfo a = new ActivityInfo();
    a.packageName = pkg;
    a.name = pkg + ".Start";
    a.applicationInfo = p.applicationInfo;
    a.exported = true;
    var packages = shadowOf(phone.context().getPackageManager());
    packages.installPackage(p);
    packages.addOrUpdateActivity(a);
    IntentFilter icon = new IntentFilter(Intent.ACTION_MAIN);
    icon.addCategory(Intent.CATEGORY_LAUNCHER);
    packages.addIntentFilterForActivity(new ComponentName(pkg, a.name), icon);
  }

  /** A messenger, a mail app, a system app and one that cannot notify. */
  void installSome() {
    install(CHAT, "WhatsApp", false, true);
    install(MAIL, "Mail", false, true);
    install("com.android.camera", "Camera", true, true);
    install("org.torch", "Torch", false, false);
  }

  void contacts(String... names) {
    shadowOf((android.app.Application) phone.context()).grantPermissions(Manifest.permission.READ_CONTACTS);
    ScreenContacts.install(names);
  }

  /** The notification listener starts; then these come, and are read: package, title, title, ... */
  void notifications(String pkg, String... titles) {
    Listener l = Robolectric.buildService(Listener.class).create().get();
    l.onListenerConnected();
    for (int i = 0; i < titles.length; i++) {
      Notification n = new Notification();
      n.extras.putCharSequence(Notification.EXTRA_TITLE, titles[i]);
      StatusBarNotification posted = new StatusBarNotification(pkg, pkg, i, null, 1, 1, 0, n,
        Process.myUserHandle(), i);
      l.onNotificationPosted(posted, null);
      l.onNotificationRemoved(posted);
    }
    idle();
  }

  /** The file of the front screen, as if saved before with id 7: these lines instead of the usual ones. */
  void front(String... lines) {
    Map<String, String> f = new LinkedHashMap<>();
    for (String s : new String[]{"id=7", "view=on", "signal=shown", "apps=all", "names=shown", "message=lights",
      "quiet=23-7", "place=", "city=", "places=", "where="}) {
      put(f, s);
    }
    for (String s : lines) put(f, s);
    StringJoiner all = new StringJoiner("\n");
    f.forEach((k, v) -> all.add(k + "=" + v));
    TestPhone.write(phone.file("front"), all.toString());
    phone.helper("front", f.get("view") + " " + f.get("id"));
  }

  private static void put(Map<String, String> m, String line) {
    int i = line.indexOf('=');
    m.put(line.substring(0, i), line.substring(i + 1));
  }

  /** The front screen is on, with all three cities; the first shows. */
  void threeCities() {
    front("place=" + ZAGREB, "city=" + ZAGREB, "places=" + ZAGREB + ";" + OSLO + ";" + BOSTON,
      "where=Croatia;Norway;Massachusetts, United States");
  }

  // ---- Lights ----

  /** Opens Lights, on its menu, and presses these keys. */
  void open(String keys) {
    controller = Robolectric.buildActivity(Main.class).setup();
    attach(controller.get());
    press(keys);
  }

  void attach(Main m) {
    main = m;
    page = ((ViewGroup) main.findViewById(android.R.id.content)).getChildAt(0);
    idle();
    draw();
  }

  void close() {
    controller.pause().stop().destroy();
    idle();
    main = null;
  }

  /** Closes Lights and forgets all that was chosen, written and reported. */
  void forget() {
    if (main != null) close();
    lights().edit().clear().apply();
    updates().edit().clear().apply();
    delete(phone.context().getFilesDir().listFiles());
    ShadowToast.reset();
  }

  private static void delete(File[] files) {
    if (files == null) return;
    for (File f : files) {
      delete(f.listFiles());
      f.delete();
    }
  }

  /** Keys by name, separated by spaces: up down left right ok enter menu back del volume, or one letter or digit. */
  boolean press(String keys) {
    boolean handled = true;
    for (String k : keys.trim().split(" +")) {
      if (!k.isEmpty()) handled &= press(code(k));
    }
    return handled;
  }

  private static int code(String k) {
    switch (k) {
      case "ok":
        return KeyEvent.KEYCODE_DPAD_CENTER;
      case "up":
      case "down":
      case "left":
      case "right":
        return KeyEvent.keyCodeFromString("KEYCODE_DPAD_" + k.toUpperCase(Locale.ROOT));
      case "volume":
        return KeyEvent.KEYCODE_VOLUME_UP;
      default:
        return KeyEvent.keyCodeFromString("KEYCODE_" + k.toUpperCase(Locale.ROOT));
    }
  }

  private boolean press(int code) {
    long t = SystemClock.uptimeMillis();
    return act(() -> send(code, KeyEvent.ACTION_DOWN, 0, t) & send(code, KEY_UP, 0, t));
  }

  static final int KEY_UP = KeyEvent.ACTION_UP;

  /** One key event; true if the app took it. */
  boolean send(int code, int action, int repeat, long down) {
    return main.dispatchKeyEvent(new KeyEvent(down, SystemClock.uptimeMillis(), action, code, repeat));
  }

  /** Holds a key down: the first event and two repeats, without a release. */
  void hold(String key) {
    long t = SystemClock.uptimeMillis();
    act(() -> {
      for (int i = 0; i < 3; i++) send(code(key), KeyEvent.ACTION_DOWN, i, t);
      return true;
    });
  }

  /** A finger on this point of the 320 dp wide page. */
  void tap(float x, float y) {
    act(() -> {
      touch(MotionEvent.ACTION_DOWN, x, y);
      return touch(MotionEvent.ACTION_UP, x, y);
    });
  }

  boolean touch(int action, float x, float y) {
    float d = page.getWidth() / 320f;
    MotionEvent e = MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), action, x * d,
      y * d, 0);
    try {
      return main.dispatchTouchEvent(e);
    } finally {
      e.recycle();
    }
  }

  /**
   * Whatever changes the page also has to ask for it to be drawn. Not if something else opens: coming back from
   * there does.
   */
  private boolean act(BooleanSupplier what) {
    String before = draw();
    shadowOf(page).clearWasInvalidated();
    boolean handled = what.getAsBoolean();
    idle();
    boolean asked = shadowOf(page).wasInvalidated();
    if (!draw().equals(before)) assertTrue("the page changed but was not drawn again",
      asked || shadowOf(main).peekNextStartedActivity() != null);
    return handled;
  }

  static void idle() { shadowOf(Looper.getMainLooper()).idle(); }

  /** Time passes, only on the clock of the test. */
  static void after(long ms) {
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
  }

  /** For work on another thread: waits, in real time, until this is true. */
  void until(String what, BooleanSupplier done) {
    long end = System.nanoTime() + 20_000_000_000L;
    while (!done.getAsBoolean()) {
      if (System.nanoTime() > end) fail("Never happened: " + what + "\n" + draw());
      java.util.concurrent.locks.LockSupport.parkNanos(2_000_000);
      idle();
    }
  }

  /** Whether the page asked to be drawn again since this was asked last. */
  boolean redrawn() {
    boolean yes = shadowOf(page).wasInvalidated();
    shadowOf(page).clearWasInvalidated();
    return yes;
  }

  /** How long until the page as it is now is drawn again by itself; -1 if not within three seconds. */
  int redrawnAfter() {
    draw();
    after(3000);
    draw(); // so that nothing from before is still waiting
    after(3000);
    draw();
    shadowOf(page).clearWasInvalidated();
    for (int ms = 1; ms <= 3000; ms++) {
      after(1);
      if (shadowOf(page).wasInvalidated()) return ms;
    }
    return -1;
  }

  /**
   * Something changes while the page is drawn, right after these words. If that frame is not how the page looks
   * from then on, the page has to be drawn again by itself.
   */
  void changesWhileDrawn(String words, Runnable change) {
    shadowOf(page).clearWasInvalidated();
    boolean[] changed = {false};
    drawn = new RecordingCanvas(page.getWidth(), page.getHeight());
    drawn.onText(words, () -> {
      change.run();
      changed[0] = true;
      assertFalse("the change alone draws the page again", shadowOf(page).wasInvalidated());
    });
    page.draw(drawn);
    assertTrue("\"" + words + "\" was not drawn", changed[0]);
    String frame = drawn.text();
    after(1000);
    boolean asked = redrawn();
    if (!draw().equals(frame)) assertTrue("the page changed while it was drawn, but is not drawn again", asked);
  }

  // ---- what there is to see ----

  /** The page now, one drawing call per line. */
  String draw() {
    drawn = new RecordingCanvas(page.getWidth(), page.getHeight());
    page.draw(drawn);
    return drawn.text();
  }

  /** The page is as in this golden file. Where the turning arc is depends on the moment, so that is left out. */
  void golden(String name) {
    String text = draw().replaceAll("(?m)^(arc .* from=)[0-9.]+", "$1*");
    ScreenGoldens.check(name, text, drawn.bitmap());
  }

  private static final Pattern TEXT = Pattern.compile("(?m)^text \"(.*)\" (\\S+) (\\S+) size=");

  /** Every text in a drawing: the text, x and y. */
  private static List<String[]> words(String drawing) {
    List<String[]> l = new ArrayList<>();
    for (Matcher m = TEXT.matcher(drawing); m.find();) l.add(new String[]{m.group(1), m.group(2), m.group(3)});
    return l;
  }

  /** All texts, in the order they are drawn, with " / " between them. */
  String texts() {
    StringJoiner s = new StringJoiner(" / ");
    for (String[] w : words(draw())) s.add(w[0]);
    return s.toString();
  }

  void shows(String text) {
    String all = texts();
    assertTrue("\"" + text + "\" is not in: " + all, all.contains(text));
  }

  void hides(String text) {
    String all = texts();
    assertFalse("\"" + text + "\" is in: " + all, all.contains(text));
  }

  /** The words at the top, and those on the last line for the two soft keys. */
  String title() {
    return at(draw(), "16", 0, 40);
  }

  String leftKey() { return at(draw(), "16", 400, 430); }
  String rightKey() { return at(draw(), "304", 400, 430); }

  private static String at(String drawing, String x, double from, double to) {
    for (String[] w : words(drawing))
      if (w[1].equals(x) && Double.parseDouble(w[2]) > from && Double.parseDouble(w[2]) <= to) return w[0];
    return "";
  }

  String selected() { return selected(draw()); }

  private static final Pattern BOX = Pattern.compile("(?m)^clip 0,(\\S+),320,(\\S+)$"),
    RING = Pattern.compile("(?m)^circle (\\S+) 76 r=21 ");

  /** The words on the selected row, or the light with the ring; else the first words of the page. */
  private static String selected(String drawing) {
    Matcher box = BOX.matcher(drawing), ring = RING.matcher(drawing);
    if (box.find()) {
      StringJoiner s = new StringJoiner(", ");
      for (String[] w : words(drawing)) {
        double y = Double.parseDouble(w[2]);
        if (y > Double.parseDouble(box.group(1)) && y <= Double.parseDouble(box.group(2))) s.add(w[0]);
      }
      return s.toString();
    }
    if (ring.find()) return "light " + at(drawing, ring.group(1), 115, 116);
    return "no row, " + words(drawing).get(0)[0];
  }

  /** The page in a few words. */
  String where() { return where(draw()); }

  private static String where(String drawing) {
    return at(drawing, "16", 0, 40) + " [" + at(drawing, "16", 400, 430) + "|" + at(drawing, "304", 400, 430)
      + "] " + selected(drawing);
  }

  // ---- what Lights did ----

  /** Every file and setting, by name. battery-ask is not here: it holds a time since the phone started. */
  Map<String, String> state() {
    Map<String, String> s = new TreeMap<>();
    files(phone.context().getFilesDir(), "", s);
    s.remove("battery-ask");
    lights().getAll().forEach((k, v) -> s.put("lights/" + k, now(v.toString())));
    updates().getAll().forEach((k, v) -> s.put("updates/" + k, now(v.toString())));
    return s;
  }

  private static void files(File dir, String path, Map<String, String> s) {
    File[] all = dir.listFiles();
    if (all == null) return;
    for (File f : all) {
      if (f.isDirectory()) files(f, path + f.getName() + "/", s);
      else s.put(path + f.getName(), content(f));
    }
  }

  static String content(File f) {
    try {
      return now(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** The current time in milliseconds, as &lt;now&gt;. Another time stays as it is. */
  static String now(String s) {
    Matcher m = Pattern.compile("(?<!\\d)\\d{13}(?!\\d)").matcher(s);
    return m.replaceAll(
      x -> Math.abs(System.currentTimeMillis() - Long.parseLong(x.group())) < 60_000 ? "<now>" : x.group());
  }

  /** What differs from an earlier state, line by line. */
  List<String> changes(Map<String, String> before) {
    Map<String, String> after = state();
    List<String> l = new ArrayList<>();
    for (String k : after.keySet()) {
      if (after.get(k).equals(before.get(k))) continue;
      List<String> lines = new ArrayList<>(Arrays.asList(after.get(k).split("\n", -1)));
      for (String had : before.getOrDefault(k, "").split("\n", -1)) {
        if (!had.isEmpty()) lines.remove(had);
      }
      l.add(k + ": " + String.join("\\n", lines));
    }
    for (String k : before.keySet()) {
      if (!after.containsKey(k)) l.add(k + " removed");
    }
    return l;
  }

  /** The next intent that was started, as action and address, or null. */
  String started() {
    Intent i = shadowOf(main).getNextStartedActivity();
    return i == null ? null : i.getAction() + (i.getData() == null ? "" : " " + i.getData());
  }

  /** The permission asked for last, with its code, or null. */
  String asked() {
    ShadowActivity.PermissionsRequest r = shadowOf(main).getLastRequestedPermission();
    return r == null ? null : String.join(" ", r.requestedPermissions) + " " + r.requestCode;
  }

  /** What stands in the LED file: the light that changed last, and how bright it is. */
  String led() {
    return content(phone.led());
  }

  // ---- tables: what each key or touch does ----

  /** Collects lines for one golden file. Each step starts from the same page, with everything set up anew. */
  final class Table {
    private final StringBuilder lines = new StringBuilder();
    private final Runnable start;

    Table(Runnable start) { this.start = start; }

    Table keys(String... steps) {
      for (String s : steps) step(s, () -> press(s));
      return this;
    }

    /** Every key the app knows, and some it does not or only while typing. */
    Table everyKey() {
      return keys("up", "down", "left", "right", "ok", "enter", "menu", "back", "2", "0", "m", "del", "volume");
    }

    Table taps(float... points) {
      for (int i = 0; i < points.length; i += 2) {
        float x = points[i], y = points[i + 1];
        step("tap " + Math.round(x) + "," + Math.round(y), () -> {
          tap(x, y);
          return true;
        });
      }
      return this;
    }

    private void step(String name, BooleanSupplier what) {
      forget();
      start.run();
      Map<String, String> before = state();
      String was = draw();
      if (lines.length() == 0) lines.append("start: ").append(where(was)).append('\n');
      boolean handled;
      try {
        handled = what.getAsBoolean();
      } catch (IndexOutOfBoundsException e) {
        lines.append(name).append(": crashes\n");
        return;
      }
      String is = draw();
      List<String> did = new ArrayList<>();
      did.add(is.equals(was) ? "nothing changes" : where(is));
      did.addAll(changes(before));
      for (String s; (s = started()) != null;) did.add("opens " + s);
      if (asked() != null) did.add("asks for " + asked());
      if (ShadowToast.getTextOfLatestToast() != null) did.add("says " + ShadowToast.getTextOfLatestToast());
      if (main.isFinishing()) did.add("closes");
      if (led().contains("0x") && !led().endsWith("0x00\n")) did.add("lights up");
      if (!handled) did.add("not handled");
      lines.append(name).append(": ").append(String.join("; ", did)).append('\n');
    }

    void golden(String name) { ScreenGoldens.check(name, lines.toString()); }
  }

  Table table(Runnable start) { return new Table(start); }
}
