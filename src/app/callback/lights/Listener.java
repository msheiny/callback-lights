package app.callback.lights;

import android.app.Notification;
import android.app.NotificationManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import app.callback.lights.helper.HelperEvents;
import app.callback.lights.people.ContactBook;
import app.callback.lights.people.RecentChats;
import app.callback.lights.player.Player;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleStore;

/**
 * Lights up for notifications. Android runs this for as long as the user lets Lights see notifications, so the
 * listening to the helper is started here too.
 *
 * <p>The user's permission is stored with the full name of this class: it cannot be renamed or moved.
 */
public class Listener extends NotificationListenerService {
  /** Not a kind of message, or not one of their own. */
  private static final int NOT_NEWS = Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_FOREGROUND_SERVICE;
  /** What some messengers add to a name, such as " (3 messages)". */
  private static final String MESSAGE_COUNT = "\\s*\\(\\d+ [^()]*\\)$";

  @Override public void onListenerConnected() {
    Log.i("Lights", "listening");
    HelperEvents.get(this).start();
    try {
      rememberChats(getActiveNotifications(), getCurrentRanking());
    } catch (RuntimeException e) {
      Log.w("Lights", "no active notifications: " + e);
    }
  }

  private void rememberChats(StatusBarNotification[] active, RankingMap ranks) {
    if (active == null) return;
    for (StatusBarNotification posted : active) {
      if (counts(posted, ranks)) chat(posted);
    }
  }

  @Override public void onNotificationPosted(StatusBarNotification posted, RankingMap ranks) {
    if (!counts(posted, ranks)) return;
    RuleStore rules = new RuleStore(this);
    String app = posted.getPackageName();
    if (rules.isRemoved(app)) return;
    // Proof that it sends notifications, whatever its manifest says.
    if (!rules.hasNotified(app)) rules.setNotified(app);
    String person = chat(posted);
    Player.get(this).play(rules.load(person != null ? person : app), posted.getKey());
  }

  @Override public void onNotificationRemoved(StatusBarNotification removed) {
    Player.get(this).stop(removed.getKey());
  }

  /** Whether this is something new to light up for. */
  static boolean counts(StatusBarNotification posted, RankingMap ranks) {
    if (posted.isOngoing() || (posted.getNotification().flags & NOT_NEWS) != 0) return false;
    Ranking rank = new Ranking();
    if (ranks == null || !ranks.getRanking(posted.getKey(), rank)) return true;
    // Silent notifications ("Checking for new messages") are not messages.
    return rank.getImportance() >= NotificationManager.IMPORTANCE_DEFAULT;
  }

  /** Remembers who this is from; returns the key of that person's own rule, or null if they have none. */
  String chat(StatusBarNotification posted) {
    String name = nameOfChat(posted.getNotification().extras);
    if (name.isEmpty()) return null;
    String app = posted.getPackageName();
    String id = posted.getNotification().getShortcutId();
    RecentChats.remember(RuleKeys.person(app, id == null ? name : id), name);
    String key = new RuleStore(this).findPerson(app, id, name);
    boolean group = posted.getNotification().extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION);
    return key != null || group ? key : new ContactBook(this).ruleForSameNumber(app, name);
  }

  /** The title of a group, or who wrote; empty if it does not say. */
  private static String nameOfChat(Bundle extras) {
    CharSequence title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
    if (title == null || title.length() == 0) title = extras.getCharSequence(Notification.EXTRA_TITLE);
    return title == null ? "" : title.toString().replaceFirst(MESSAGE_COUNT, "").trim();
  }
}
