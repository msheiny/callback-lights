package app.callback.lights.rules;

/**
 * What the lights do for one app, event or person. Kept by {@link RuleStore} as
 * "lamps,mode,time,speed,level,on".
 */
public final class Rule {
  /** The lights on the phone: red, orange, yellow, green and blue. */
  public static final int LAMP_COUNT = 5;

  // Values of mode.
  public static final int STEADY = 0;
  public static final int BLINK = 1;
  public static final int FADE = 2;
  public static final int CHASE = 3;

  // Values of time: an index into SECONDS, or UNTIL_READ for a rule without a fixed end.
  private static final int FIFTEEN_SECONDS = 1;
  public static final int UNTIL_READ = 4;
  private static final int[] SECONDS = {5, 15, 30, 60};

  // Values of speed.
  public static final int SLOW = 0;
  public static final int NORMAL = 1;
  public static final int FAST = 2;

  // Values of level.
  public static final int LOW = 0;
  public static final int MEDIUM = 1;
  public static final int HIGH = 2;

  /** By speed: how long a blink stays on, a fade takes to its peak, and a chase stays on one light. */
  private static final int[] PHASE_MILLIS = {900, 500, 220};

  private static final int ALL_LAMPS = 0b11111;
  private static final int RED = 0b00001;
  private static final int ORANGE = 0b00010;
  private static final int GREEN = 0b01000;
  private static final int BLUE = 0b10000;

  /** The chosen lights, one bit each: bit 0 is red, bit 4 is blue, in the order they sit on the phone. */
  public int lamps;
  public int mode = STEADY;
  public int time = FIFTEEN_SECONDS;
  public int speed = NORMAL;
  public int level = MEDIUM;
  /** Off keeps the settings but plays nothing. */
  public boolean on = true;

  public Rule() { }

  private Rule(int lamps, int mode, int time, int speed, int level) {
    this.lamps = lamps;
    this.mode = mode;
    this.time = time;
    this.speed = speed;
    this.level = level;
  }

  /** The rule something has until the user changes it. Without one of its own it has no lights. */
  static Rule defaultFor(String key) {
    switch (key) {
      case RuleKeys.WHATSAPP: return new Rule(GREEN, BLINK, FIFTEEN_SECONDS, NORMAL, MEDIUM);
      case RuleKeys.CALL: return new Rule(ALL_LAMPS, CHASE, UNTIL_READ, FAST, MEDIUM);
      case RuleKeys.MISSED_CALL: return new Rule(RED, BLINK, UNTIL_READ, SLOW, MEDIUM);
      case RuleKeys.LOW_BATTERY: return new Rule(ORANGE, BLINK, FIFTEEN_SECONDS, NORMAL, MEDIUM);
      case RuleKeys.SMS: return new Rule(BLUE, BLINK, FIFTEEN_SECONDS, NORMAL, MEDIUM);
      case RuleKeys.CHARGING: return new Rule(RED, FADE, UNTIL_READ, SLOW, LOW);
      case RuleKeys.BATTERY_FULL: return new Rule(GREEN, STEADY, UNTIL_READ, NORMAL, LOW);
      default: return new Rule();
    }
  }

  /** Reads what {@link #format} wrote. A rule from an old version has no sixth field, and is on. */
  static Rule parse(String stored) {
    String[] fields = stored.split(",");
    Rule rule = new Rule();
    rule.lamps = Integer.parseInt(fields[0]);
    rule.mode = Integer.parseInt(fields[1]);
    rule.time = Integer.parseInt(fields[2]);
    rule.speed = Integer.parseInt(fields[3]);
    rule.level = Integer.parseInt(fields[4]);
    rule.on = fields.length < 6 || fields[5].equals("1");
    return rule;
  }

  String format() {
    return lamps + "," + mode + "," + time + "," + speed + "," + level + "," + (on ? 1 : 0);
  }

  /** Whether this rule lights anything at all. */
  public boolean plays() { return on && lamps != 0; }

  public boolean has(int lamp) { return (lamps >> lamp & 1) == 1; }

  public boolean lastsUntilRead() { return time == UNTIL_READ; }

  /** How long to play. Only for a rule that does not last until read. */
  public long durationMillis() { return SECONDS[time] * 1000L; }

  /** How bright a light is after this many milliseconds, from 0 to 1. */
  public float glow(int lamp, long elapsed) {
    if (!has(lamp)) return 0;
    int phase = PHASE_MILLIS[speed];
    switch (mode) {
      case BLINK: return elapsed / phase % 2 == 0 ? 1 : 0;
      case FADE: return (float) (1 - Math.cos(Math.PI * elapsed / phase)) / 2;
      case CHASE:
        int chosenBefore = Integer.bitCount(lamps & ((1 << lamp) - 1));
        return elapsed / phase % Integer.bitCount(lamps) == chosenBefore ? 1 : 0;
      default: return 1;
    }
  }
}
