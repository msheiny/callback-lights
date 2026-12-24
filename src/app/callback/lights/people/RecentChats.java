package app.callback.lights.people;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Chats that had a notification lately, so that a person can be picked from a list. Only in memory, and only
 * for the main thread: the notification listener fills it and the page of people reads it.
 */
public final class RecentChats {
  private static final int MOST = 60;

  /** The key of a chat's rule and its name, newest last. */
  static final Map<String, String> chats = new LinkedHashMap<>();

  private RecentChats() { }

  public static void remember(String key, String name) {
    chats.remove(key); // or it would stay at its old place
    chats.put(key, name);
    if (chats.size() > MOST) chats.remove(chats.keySet().iterator().next());
  }

  /** Keys and names, newest last. */
  public static Map<String, String> all() { return Collections.unmodifiableMap(chats); }
}
