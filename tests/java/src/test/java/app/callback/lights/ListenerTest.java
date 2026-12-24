package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Looper;
import android.os.UserHandle;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.NotificationListenerService.RankingMap;
import android.service.notification.StatusBarNotification;
import app.callback.lights.people.RecentChatsAccess;
import app.callback.lights.player.PlayerAccess;
import java.time.Duration;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowNotificationListenerService;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

/** What plays is written as "key lamps". */
@RunWith(RobolectricTestRunner.class)
public class ListenerTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();
  @org.junit.Rule public final LocalTime clock = new LocalTime();

  private static final String CHAT = "org.chat", KEY = "0|org.chat|1|null|10001";
  private Listener listener;

  @Before public void connect() {
    clock.set(12, 0);
    listener = Robolectric.setupService(Listener.class);
  }

  // ---- the app's classes, in one place ----

  private static boolean counts(StatusBarNotification n, RankingMap ranks) { return Listener.counts(n, ranks); }
  private String chat(StatusBarNotification n) { return listener.chat(n); }
  private static String recent() { return RecentChatsAccess.chats.toString(); }

  private String playing() {
    shadowOf(Looper.getMainLooper()).idle();
    return PlayerAccess.playing(phone.context());
  }

  private SharedPreferences prefs() { return phone.context().getSharedPreferences("lights", 0); }
  private void rule(String key, int lamps) { prefs().edit().putString("r:" + key, lamps + ",0,1,1,1,1").commit(); }

  private void person(String key, String name, int lamps) {
    prefs().edit().putString("n:" + key, name).commit();
    rule(key, lamps);
  }

  private Notification.Builder from(String title) {
    return new Notification.Builder(phone.context(), "c").setContentTitle(title);
  }

  private static StatusBarNotification sbn(Notification n) {
    return new StatusBarNotification(CHAT, CHAT, 1, null, 10001, 0, 0, n, UserHandle.getUserHandleForUid(10001),
      0);
  }

  private static StatusBarNotification flagged(int flags) {
    Notification n = new Notification();
    n.flags = flags;
    return sbn(n);
  }

  private StatusBarNotification message(String title) { return sbn(from(title).build()); }

  private StatusBarNotification message(String title, String id) {
    return sbn(from(title).setShortcutId(id).build());
  }

  private StatusBarNotification group(String title, String sender, String id) {
    Notification n = from(sender).setShortcutId(id).build();
    n.extras.putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, title);
    n.extras.putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, true);
    return sbn(n);
  }

  private static RankingMap ranked(String key, int importance) {
    Ranking r = new Ranking();
    ReflectionHelpers.setField(r, "mKey", key);
    ReflectionHelpers.setField(r, "mImportance", importance);
    return ReflectionHelpers.callConstructor(RankingMap.class,
      ClassParameter.from(Ranking[].class, new Ranking[]{r}));
  }

  // ---- what counts ----

  @Test public void onlyNewsCounts() {
    assertTrue(counts(flagged(0), null));
    assertTrue(counts(flagged(Notification.FLAG_AUTO_CANCEL), null));
    assertFalse(counts(flagged(Notification.FLAG_ONGOING_EVENT), null));
    assertFalse(counts(flagged(Notification.FLAG_GROUP_SUMMARY), null));
    assertFalse(counts(flagged(Notification.FLAG_FOREGROUND_SERVICE), null));
    assertFalse(counts(flagged(Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_AUTO_CANCEL), null));
  }

  @Test public void silentOnesDoNotCount() {
    StatusBarNotification n = flagged(0);
    assertEquals(KEY, n.getKey());
    assertFalse(counts(n, ranked(KEY, 0)));
    assertFalse(counts(n, ranked(KEY, 2)));
    assertTrue(counts(n, ranked(KEY, 3)));
    assertTrue(counts(n, ranked(KEY, 4)));
    assertTrue("nothing known about this one", counts(n, ranked("other", 0)));
  }

  // ---- who it is from ----

  @Test public void remembersChatsNewestLast() {
    assertNull(chat(message("Ann", "7")));
    assertNull(chat(message("Bea")));
    assertEquals("{org.chat/7=Ann, org.chat/Bea=Bea}", recent());
    chat(message("Annie", "7"));
    assertEquals("{org.chat/Bea=Bea, org.chat/7=Annie}", recent());
  }

  @Test public void remembersSixtyChats() {
    for (int i = 1; i <= 60; i++) chat(message("n" + i));
    assertEquals(60, RecentChatsAccess.chats.size());
    assertTrue(RecentChatsAccess.chats.containsKey("org.chat/n1"));
    chat(message("n61"));
    assertEquals(60, RecentChatsAccess.chats.size());
    assertFalse(RecentChatsAccess.chats.containsKey("org.chat/n1"));
    assertTrue(RecentChatsAccess.chats.containsKey("org.chat/n2"));
    assertTrue(RecentChatsAccess.chats.containsKey("org.chat/n61"));
  }

  private String nameOf(String title) {
    RecentChatsAccess.chats.clear();
    chat(message(title));
    return recent();
  }

  @Test public void takesTheNumberOfMessagesOffTheName() {
    assertEquals("{org.chat/Mia=Mia}", nameOf("Mia (3 messages)"));
    assertEquals("{org.chat/Mia=Mia}", nameOf("  Mia   (12 neue Nachrichten)"));
    assertEquals("{org.chat/Mia (work)=Mia (work)}", nameOf("Mia (work)"));
    assertEquals("{org.chat/Mia (3)=Mia (3)}", nameOf("Mia (3)"));
    assertEquals("{org.chat/Mia (3 messages) x=Mia (3 messages) x}", nameOf("Mia (3 messages) x"));
    assertEquals("{org.chat/Mia (a)=Mia (a)}", nameOf("Mia (a) (2 new)"));
  }

  @Test public void ignoresWhatHasNoName() {
    for (String title : new String[]{null, "", "   ", "(3 messages)"}) {
      assertNull(chat(message(title)));
      assertEquals("{}", recent());
    }
  }

  @Test public void aGroupGoesByItsTitle() {
    person("org.chat/g", "Family", 2);
    person("org.chat/Ann", "Ann", 4);
    assertEquals("org.chat/g", chat(group("Family (2 messages)", "Ann", "g")));
    assertEquals("{org.chat/g=Family}", recent());
    assertNull("not by who wrote", chat(group("Work", "Ann", "w")));
    chat(group("", "Ann", "e"));
    assertEquals("without a title it has only the sender's name", "Ann",
      RecentChatsAccess.chats.get("org.chat/e"));
  }

  @Test public void findsWhoHasLightsOfTheirOwn() {
    person("org.chat/7", "+381 60", 2);
    assertEquals("org.chat/7", chat(message("Ann", "7")));
    assertEquals("Ann", prefs().getString("n:org.chat/7", null));
    assertEquals("by name without an id", "org.chat/7", chat(message("Ann")));
    assertNull(chat(message("Bea", "8")));
  }

  @Test public void looksInTheContactsForOnePersonNotForAGroup() {
    AddressBook.install().add("Mum", "060 123 4567").add("Ann", "+381601234567");
    person("org.chat/Mum", "Mum", 2);
    assertEquals("org.chat/Mum", chat(message("Ann", "7")));
    assertNull(chat(group("Ann", "Bea", "g")));
  }

  // ---- posting and removing ----

  private void posted(StatusBarNotification n) { listener.onNotificationPosted(n, null); }

  @Test public void playsTheRuleOfTheApp() {
    rule(CHAT, 4);
    posted(message("Ann"));
    assertEquals(KEY + " 4", playing());
    assertTrue(prefs().getBoolean("s:org.chat", false));
    listener.onNotificationRemoved(message("Ann"));
    assertEquals("", playing());
  }

  @Test public void removingAnotherOneChangesNothing() {
    rule(CHAT, 4);
    posted(message("Ann"));
    listener.onNotificationRemoved(new StatusBarNotification(CHAT, CHAT, 2, null, 10001, 0, 0, new Notification(),
      UserHandle.getUserHandleForUid(10001), 0));
    assertEquals(KEY + " 4", playing());
  }

  @Test public void playsTheRuleOfThePerson() {
    rule(CHAT, 4);
    person("org.chat/7", "Ann", 16);
    posted(message("Ann", "7"));
    assertEquals(KEY + " 16", playing());
    posted(message("Bea", "8"));
    assertEquals(KEY + " 4", playing());
  }

  @Test public void aPersonWhoseLightsAreOffIsNotLitAsTheApp() {
    rule(CHAT, 4);
    person("org.chat/7", "Ann", 16);
    prefs().edit().putString("r:org.chat/7", "16,0,1,1,1,0").commit();
    posted(message("Ann", "7"));
    assertEquals("", playing());
  }

  @Test public void anAppWithoutLightsIsStillRemembered() {
    posted(message("Ann"));
    assertEquals("", playing());
    assertTrue(prefs().contains("s:org.chat"));
    assertEquals("{org.chat/Ann=Ann}", recent());
  }

  @Test public void anAppOffTheListIsLeftAlone() {
    rule(CHAT, 4);
    prefs().edit().putBoolean("l:org.chat", false).commit();
    posted(message("Ann"));
    assertEquals("", playing());
    assertFalse(prefs().contains("s:org.chat"));
    assertEquals("{}", recent());
  }

  @Test public void whatDoesNotCountIsLeftAlone() {
    rule(CHAT, 4);
    listener.onNotificationPosted(message("Ann"), ranked(KEY, 2));
    posted(flagged(Notification.FLAG_ONGOING_EVENT));
    assertEquals("", playing());
    assertFalse(prefs().contains("s:org.chat"));
    assertEquals("{}", recent());
  }

  @Test public void connectingListensAndRemembersWhoWrote() {
    rule(CHAT, 4);
    ShadowNotificationListenerService shadow = (ShadowNotificationListenerService) shadowOf(
      (android.app.Service) listener);
    shadow.addActiveNotification(message("Ann", "7"));
    shadow.addActiveNotification(flagged(Notification.FLAG_ONGOING_EVENT));
    phone.battery("status", "Charging");
    listener.onListenerConnected();
    assertEquals("{org.chat/7=Ann}", recent());
    assertEquals("old ones do not play, only charging", "@ambient 1", playing());
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1));
    assertEquals("@ambient 1", playing());
  }
}
