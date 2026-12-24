package app.callback.lights.rules;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The names rules are stored under: the package of an app, an event of the phone (they start with "@"),
 * or "package/chat" and "event/name" for one person or group. Package names have no slash.
 */
public final class RuleKeys {
  public static final String CALL = "@call";
  public static final String MISSED_CALL = "@missed";
  public static final String SMS = "@sms";
  public static final String LOW_BATTERY = "@low";
  public static final String CHARGING = "@charge";
  public static final String BATTERY_FULL = "@full";
  public static final String WHATSAPP = "com.whatsapp";

  /** The events the helper reports, in the order of the list. */
  public static final List<RuleOwner> EVENTS = Collections.unmodifiableList(Arrays.asList(
    new RuleOwner(CALL, "Calls"),
    new RuleOwner(MISSED_CALL, "Missed call"),
    new RuleOwner(SMS, "SMS"),
    new RuleOwner(CHARGING, "Charging"),
    new RuleOwner(BATTERY_FULL, "Battery full"),
    new RuleOwner(LOW_BATTERY, "Battery low")));

  private RuleKeys() { }

  public static boolean isEvent(String key) { return key.startsWith("@"); }

  /** The key of one person in an app. The id is the app's own for the chat, or the name if it has none. */
  public static String person(String app, String id) { return app + "/" + id; }

  public static boolean isPerson(String key) { return key.indexOf('/') > 0; }

  /** The app or event a person belongs to; any other key as it is. */
  public static String appOf(String key) { return isPerson(key) ? key.substring(0, key.indexOf('/')) : key; }
}
