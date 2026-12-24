package app.callback.lights.rules;

/** The words for the settings of a rule, in the order of their values. */
public final class RuleLabels {
  public static final String[] MODES = {"Steady", "Blink", "Fade", "Chase"};
  public static final String[] TIMES = {"5 s", "15 s", "30 s", "60 s", "Until read"};
  public static final String[] SPEEDS = {"Slow", "Normal", "Fast"};
  public static final String[] LEVELS = {"Low", "Medium", "High"};

  private RuleLabels() { }

  /** How long a rule lasts. Without a fixed end the words depend on what it is for. */
  public static String time(int time, String key) {
    if (time != Rule.UNTIL_READ) return TIMES[time];
    switch (RuleKeys.appOf(key)) {
      case RuleKeys.LOW_BATTERY: return "10 min";
      case RuleKeys.CALL: return "While ringing";
      case RuleKeys.CHARGING:
      case RuleKeys.BATTERY_FULL: return "All the time";
      default: return TIMES[time];
    }
  }

  /** The rule in one line, as under the name in the list. */
  public static String summary(Rule rule, String key) {
    if (!rule.on) return "Off";
    if (rule.lamps == 0) return "No lights";
    return MODES[rule.mode] + ", " + time(rule.time, key).toLowerCase();
  }
}
