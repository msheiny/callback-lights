package app.callback.lights;

import android.content.Context;
import android.os.*;
import android.util.Log;
import java.io.*;

/** Drives the five lights. One thing plays at a time; the newest wins, except that nothing interrupts a ringing call. */
class Player {
  /** Not final, so that tests can use a file of their own. */
  static String FILE = "/sys/class/leds/aw91xxx_led/dim";
  /** After this long an "until read" rule stops moving and just stays lit, so the phone can sleep. */
  static final long MOVE_MAX = 10 * 60000, FOREVER = Long.MAX_VALUE / 2;
  static final int[] LEVEL = {0x18, 0x60, 0xff};
  static final String AMBIENT = "@ambient";

  /** Not final, so that tests can use the main looper. */
  static Handler h;
  static { HandlerThread t = new HandlerThread("lights"); t.start(); h = new Handler(t.getLooper()); }
  static final Runnable TICK = Player::tick, RESUME = Player::resume;
  static final int[] now = {-1, -1, -1, -1, -1};
  static PowerManager.WakeLock lock;
  static Context app;
  static Rule rule;
  /** Charging: on the cable, so it may last, and it comes back after anything else has played. */
  static Rule ambient;
  static volatile String key;
  static volatile long start;
  static long end;

  /** key names what is playing: a notification's key, an event, or "test". */
  static void play(Context c, Rule r, String k) {
    boolean test = k.equals("test");
    long quiet = test ? -1 : Rule.untilQuiet(c);
    if (quiet == 0 || r.lamps == 0 || !r.on && !test) return;
    app = c.getApplicationContext();
    h.post(() -> {
      if (Events.CALL.equals(key) && !k.equals(Events.CALL)) return;
      start = SystemClock.elapsedRealtime(); key = k;
      // A low battery is not worth draining further.
      long open = test ? 15000 : k.equals(Events.LOW) ? MOVE_MAX : FOREVER;
      begin(r, k, r.time != Rule.UNTIL_READ ? Rule.SECONDS[r.time] * 1000L : open, quiet);
    });
  }

  static void begin(Rule r, String k, long total, long quiet) {
    h.removeCallbacks(TICK); h.removeCallbacks(RESUME);
    if (quiet > 0) total = Math.min(total, quiet);
    rule = r; end = start + total;
    if (lock == null) { lock = app.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lights:play"); lock.setReferenceCounted(false); }
    if (lock.isHeld()) lock.release();
    if (!k.equals(AMBIENT)) lock.acquire(Math.min(total, MOVE_MAX) + 2000);
    else if (r.mode != 0) lock.acquire();
    Log.i("Lights", "play " + (k.contains("|") ? k.split("\\|")[1] : k) + " lamps=" + r.lamps + " mode=" + r.mode + " ms=" + total);
    tick();
  }

  static void stop(String k) {
    h.post(() -> { if (k.equals(key)) off(); });
  }

  /** Ends this one if it was to last until read. */
  static void read(String k) {
    h.post(() -> { if (k.equals(key) && rule.time == Rule.UNTIL_READ) off(); });
  }

  /** What to show while charging; null for nothing. */
  static void ambient(Context c, Rule r) {
    app = c.getApplicationContext();
    h.post(() -> {
      ambient = r;
      if (key == null || key.equals(AMBIENT)) off();
    });
  }

  static void resume() {
    if (ambient == null || key != null) return;
    long quiet = Rule.untilQuiet(app);
    if (quiet == 0) { h.postDelayed(RESUME, 5 * 60000); return; }
    start = SystemClock.elapsedRealtime(); key = AMBIENT;
    begin(ambient, AMBIENT, FOREVER, quiet);
  }

  static void off() {
    h.removeCallbacks(TICK); h.removeCallbacks(RESUME);
    for (int i = 0; i < 5; i++) set(i, 0);
    key = null;
    if (lock != null && lock.isHeld()) lock.release();
    Log.i("Lights", "off");
    resume();
  }

  static void tick() {
    long t = SystemClock.elapsedRealtime();
    if (t >= end) { off(); return; }
    boolean tired = t - start > MOVE_MAX && !AMBIENT.equals(key), still = rule.mode == 0 || tired;
    for (int i = 0; i < 5; i++) set(i, Math.round(LEVEL[rule.level] * (still ? rule.has(i) ? 1 : 0 : rule.glow(i, t - start))));
    if (tired && lock.isHeld()) lock.release();
    h.postDelayed(TICK, still ? Math.min(end - t, 60000) : 40);
  }

  static void set(int lamp, int v) {
    if (now[lamp] == v) return;
    try (FileOutputStream f = new FileOutputStream(FILE)) {
      f.write(String.format("0x%02x 0x%02x\n", lamp, v).getBytes());
      now[lamp] = v;
    } catch (IOException e) { Log.e("Lights", "write failed: " + e); now[lamp] = -1; }
  }

  static boolean reachable() { return new File(FILE).canWrite(); }
}
