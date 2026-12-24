package app.callback.lights.player;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import app.callback.lights.rules.QuietHours;
import app.callback.lights.rules.Rule;
import app.callback.lights.rules.RuleKeys;

/**
 * Decides what the lights show. One thing plays at a time; the newest wins, except that nothing interrupts
 * a ringing call. While the phone charges, the ambient rule shows whenever nothing else plays.
 *
 * <p>There is one player for the app. Its public methods can be called from any thread: they hand the work to
 * the player's own thread, which alone touches the lights, the wake lock and the fields that are not volatile.
 */
public final class Player {
  /** The key while the user tries a rule on its page. */
  public static final String TEST = "test";
  /** The key while the ambient rule plays. */
  private static final String AMBIENT = "@ambient";

  private static final long TEST_MILLIS = 15_000;
  /** After this long a rule stops moving and just stays lit, so that the phone can sleep. */
  private static final long MOVE_MILLIS = 10 * 60_000;
  private static final long FOREVER = Long.MAX_VALUE / 2;

  private static final long FRAME_MILLIS = 40;
  private static final long STILL_CHECK_MILLIS = 60_000;
  private static final long QUIET_CHECK_MILLIS = 5 * 60_000;
  /** The phone stays awake this much longer than a rule plays, to turn the lights off in time. */
  private static final long WAKE_MARGIN_MILLIS = 2000;

  /** By level of a rule: low, medium, high. */
  private static final int[] BRIGHTNESS = {0x18, 0x60, 0xff};

  /** Guarded by the class. */
  private static Player instance;

  // Those that are not private are for the tests to look at.
  private final Context context;
  final Handler handler;
  final Lamps lamps;
  private final QuietHours quietHours;
  private final Runnable tick = this::tick;
  private final Runnable resumeAmbient = this::resumeAmbient;

  /** What is playing: the key of a notification, an event, TEST or AMBIENT; null for nothing. */
  volatile String key;
  /** When it started, on the clock that runs on while the phone sleeps. */
  private volatile long start;

  Rule rule;
  private long end;
  private Rule ambient;
  private PowerManager.WakeLock wakeLock;

  public static synchronized Player get(Context context) {
    if (instance == null) {
      HandlerThread thread = new HandlerThread("lights");
      thread.start();
      instance = new Player(context, new Handler(thread.getLooper()), new Lamps(Lamps.DRIVER));
    }
    return instance;
  }

  /** Lets a test take the place of the thread and of the lights. */
  static synchronized void replace(Player player) { instance = player; }

  Player(Context context, Handler handler, Lamps lamps) {
    this.context = context.getApplicationContext();
    this.handler = handler;
    this.lamps = lamps;
    quietHours = new QuietHours(this.context);
  }

  // ---- from any thread ----

  /**
   * Plays a rule, unless it has no lights or it is off or quiet now. A test plays even then.
   *
   * @param key names what is playing, to stop it later: the key of a notification, an event, or TEST
   */
  public void play(Rule rule, String key) {
    boolean test = key.equals(TEST);
    long untilQuiet = test ? QuietHours.NEVER : quietHours.millisUntilStart();
    if (untilQuiet == 0 || rule.lamps == 0 || !rule.on && !test) return;
    handler.post(() -> {
      if (RuleKeys.CALL.equals(this.key) && !key.equals(RuleKeys.CALL)) return;
      begin(rule, key, rule.lastsUntilRead() ? openEndedMillis(key) : rule.durationMillis(), untilQuiet);
    });
  }

  /** Stops what plays under this key; nothing if something else plays. */
  public void stop(String key) {
    handler.post(() -> {
      if (key.equals(this.key)) turnOff();
    });
  }

  /** The user has seen what this key stands for: stops it if its rule lasts until then. */
  public void markRead(String key) {
    handler.post(() -> {
      if (key.equals(this.key) && rule.lastsUntilRead()) turnOff();
    });
  }

  /** What to show while charging, for as long as the cable is in; null for nothing. */
  public void setAmbient(Rule rule) {
    handler.post(() -> {
      ambient = rule;
      if (key == null || key.equals(AMBIENT)) turnOff();
    });
  }

  public boolean isPlaying(String key) { return key.equals(this.key); }

  /** Milliseconds since what plays now, or played last, was started. */
  public long elapsedMillis() { return SystemClock.elapsedRealtime() - start; }

  /** Whether the app may write to the lights. */
  public boolean canReachLamps() { return lamps.isReachable(); }

  // ---- on the player's thread ----

  /** How long a rule without a fixed end plays. A low battery is not worth draining further. */
  private static long openEndedMillis(String key) {
    if (key.equals(TEST)) return TEST_MILLIS;
    return key.equals(RuleKeys.LOW_BATTERY) ? MOVE_MILLIS : FOREVER;
  }

  private void begin(Rule rule, String key, long duration, long untilQuiet) {
    cancelTimers();
    long total = untilQuiet > 0 ? Math.min(duration, untilQuiet) : duration;
    start = SystemClock.elapsedRealtime();
    end = start + total;
    this.key = key;
    this.rule = rule;
    stayAwake(total);
    Log.i("Lights", "play " + forLog(key) + " lamps=" + rule.lamps + " mode=" + rule.mode + " ms=" + total);
    tick();
  }

  /** While moving, but not for longer than a rule may move. Charging can keep the phone awake all along. */
  private void stayAwake(long total) {
    if (wakeLock == null) {
      PowerManager power = context.getSystemService(PowerManager.class);
      wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lights:play");
      wakeLock.setReferenceCounted(false);
    }
    letSleep();
    if (!key.equals(AMBIENT)) wakeLock.acquire(Math.min(total, MOVE_MILLIS) + WAKE_MARGIN_MILLIS);
    else if (rule.mode != Rule.STEADY) wakeLock.acquire();
  }

  private void letSleep() {
    if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
  }

  /** The key of a notification is "user|package|id|tag|uid", and the tag can hold a phone number: only the package. */
  private static String forLog(String key) { return key.contains("|") ? key.split("\\|")[1] : key; }

  /** Shows the present moment of the rule, and comes back for the next one. */
  private void tick() {
    long now = SystemClock.elapsedRealtime();
    if (now >= end) {
      turnOff();
      return;
    }
    boolean movedLongEnough = now - start > MOVE_MILLIS && !AMBIENT.equals(key);
    boolean still = rule.mode == Rule.STEADY || movedLongEnough;
    for (int lamp = 0; lamp < Rule.LAMP_COUNT; lamp++) {
      float glow = still ? (rule.has(lamp) ? 1 : 0) : rule.glow(lamp, now - start);
      lamps.set(lamp, Math.round(BRIGHTNESS[rule.level] * glow));
    }
    if (movedLongEnough) letSleep();
    handler.postDelayed(tick, still ? Math.min(end - now, STILL_CHECK_MILLIS) : FRAME_MILLIS);
  }

  private void turnOff() {
    cancelTimers();
    for (int lamp = 0; lamp < Rule.LAMP_COUNT; lamp++) lamps.set(lamp, 0);
    key = null;
    letSleep();
    Log.i("Lights", "off");
    resumeAmbient();
  }

  /** Back to charging once nothing else plays. In quiet hours it looks again every few minutes. */
  private void resumeAmbient() {
    if (ambient == null || key != null) return;
    long untilQuiet = quietHours.millisUntilStart();
    if (untilQuiet == 0) handler.postDelayed(resumeAmbient, QUIET_CHECK_MILLIS);
    else begin(ambient, AMBIENT, FOREVER, untilQuiet);
  }

  private void cancelTimers() {
    handler.removeCallbacks(tick);
    handler.removeCallbacks(resumeAmbient);
  }
}
