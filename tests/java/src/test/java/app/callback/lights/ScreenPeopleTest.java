package app.callback.lights;

import static org.junit.Assert.*;

import android.content.pm.PackageManager;
import org.junit.Test;
import org.robolectric.annotation.Config;

/** Choosing a person who gets lights of their own. */
public class ScreenPeopleTest extends ScreenCase {
  /** From the menu to the people of WhatsApp, the seventh row of the list. */
  private static final String PEOPLE = "down ok down down down down down down ok up up ok";
  private static final String[] SOME = {"Ana Mikić", "Mia", "Čedo", "Bruno", "Dora", "mama", "123 Taxi"};

  private void start() {
    access(true);
    helper(VERSION);
    open(PEOPLE);
  }

  private void installed() {
    install(CHAT, "WhatsApp", false, true);
    install(MAIL, "Mail", false, true);
  }

  @Test public void withoutPermission() {
    installed();
    start();
    golden("people-no-permission");
    assertEquals("android.permission.READ_CONTACTS 1", asked());
  }

  @Test public void permissionGiven() {
    installed();
    start();
    contacts(SOME);
    shows("No contacts with a number."); // the list is still the one from before
    main.onRequestPermissionsResult(1, new String[]{"android.permission.READ_CONTACTS"},
      new int[]{PackageManager.PERMISSION_GRANTED});
    assertEquals("Type a name to search [Back|] 123 Taxi, Contact", where());
  }

  /** The answer comes when the page is no longer open. */
  @Test public void permissionGivenLate() {
    installed();
    start();
    press("back");
    contacts(SOME);
    main.onRequestPermissionsResult(1, new String[]{"android.permission.READ_CONTACTS"},
      new int[]{PackageManager.PERMISSION_GRANTED});
    assertEquals("WhatsApp [Back|Test] Add a person", where());
  }

  @Test public void noContacts() {
    installed();
    contacts();
    start();
    golden("people-none");
    assertNull(asked());
  }

  @Test public void contactsInOrder() {
    installed();
    contacts(SOME);
    start();
    golden("people-contacts");
    press("up");
    golden("people-scrolled");
  }

  /** Those who wrote come first, the newest on top, and not again as contacts. */
  @Test public void whoWroteLately() {
    installed();
    contacts("Mia", "Bruno");
    notifications(CHAT, "Zoe", "Mia (3 messages)");
    notifications(MAIL, "Someone else");
    start();
    golden("people-recent");
  }

  /** Without the contacts there are still those who wrote. */
  @Test public void whoWroteLatelyWithoutPermission() {
    installed();
    notifications(CHAT, "Zoe");
    start();
    assertEquals("Zoe, Wrote recently", selected());
    hides("To choose from your contacts,");
  }

  /** Whoever has lights of their own is not offered again. */
  @Test public void withoutThoseInTheList() {
    installed();
    contacts("Mia", "Bruno");
    notifications(CHAT, "Zoe", "Mia");
    lights().edit().putString("n:" + CHAT + "/Mia", "Mia").putString("n:" + CHAT + "/Zoe", "Zoe").commit();
    access(true);
    helper(VERSION);
    open("down ok down down down down down down ok up up ok");
    assertEquals("Bruno, Contact", selected());
    press("down");
    assertEquals("Bruno, Contact", selected());
  }

  @Test public void searching() {
    installed();
    contacts(SOME);
    start();
    press("m");
    golden("people-search");
    press("a");
    assertEquals("mama, Contact", selected());
    press("down");
    assertEquals("mama, Contact", selected());
    press("q");
    golden("people-nobody");
    press("back back");
    assertEquals("Search: M|", title());
    press("back");
    assertEquals("Type a name to search [Back|] 123 Taxi, Contact", where());
    press("c");
    assertEquals("Čedo, Contact", selected()); // without its mark
  }

  @Test public void typingOnNumbers() {
    installed();
    contacts(SOME);
    start();
    press("6");
    assertEquals("Search: M", title());
    press("4 4 4");
    assertEquals("Search: Mi", title());
    assertEquals("Ana Mikić, Contact", selected());
    after(1000);
    assertEquals("Search: Mi|", title());
    press("2");
    assertEquals("Mia, Contact", selected());
    press("2 2 2");
    assertEquals("Search: Mi2", title());
    shows("Nobody found.");
    press("del del del 1");
    assertEquals("123 Taxi, Contact", selected());
  }

  /** Left and right go to the next first letter; back to the first with it. */
  @Test public void byLetter() {
    installed();
    contacts("Ana", "ante", "Bruno", "Bela", "Mia", "mama");
    notifications(CHAT, "Ana P", "Mia Q");
    start();
    StringBuilder s = new StringBuilder(selected()).append('\n');
    for (String k : new String[]{"right", "right", "right", "right", "right", "left", "left", "left", "down",
      "left", "left", "left"}) {
      press(k);
      s.append(k).append(": ").append(selected()).append('\n');
    }
    ScreenGoldens.check("people-letters", s.toString());
  }

  /** The person starts with the lights of the app, turned on. */
  @Test public void adding() {
    installed();
    contacts(SOME);
    lights().edit().putString("r:" + CHAT, "5,2,3,0,2,0").commit();
    start();
    press("m i a ok");
    assertEquals("Mia [Back|Test] light Red", where());
    assertEquals("5,2,3,0,2,1", state().get("lights/r:" + CHAT + "/Mia"));
    assertEquals("Mia", state().get("lights/n:" + CHAT + "/Mia"));
    press("back");
    assertEquals("Mia, Fade, 60 s", selected());
    press("up");
    assertEquals("WhatsApp, Off", selected());
  }

  @Test public void forCallsToo() {
    contacts("Mia");
    access(true);
    helper(VERSION);
    open("down ok ok up up ok ok back");
    assertEquals("Notifications [Back|Quiet hours] Mia, Chase, while ringing", where());
    assertEquals("Mia", state().get("lights/n:@call/Mia"));
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    installed();
    contacts(SOME);
    table(this::start)
      .keys("up", "down", "left", "right", "ok", "enter", "menu", "back", "2", "0", "5", "m", "del", "volume",
        "m back", "m back back", "m del", "m ok", "q ok", "q down", "q left", "back back")
      .taps(160, 45, 5, 47, 315, 101, 160, 103, 160, 381, 100, 384, 170, 384).golden("people-keys");
    table(() -> {
      start();
      press("m");
    }).taps(160, 60, 100, 384).golden("people-keys-typed");
  }
}
