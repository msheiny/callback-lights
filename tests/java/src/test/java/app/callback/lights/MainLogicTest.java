package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.content.Intent;
import app.callback.lights.helper.Battery;
import app.callback.lights.helper.HelperAccess;
import app.callback.lights.helper.Tweaks;
import app.callback.lights.people.RecentChatsAccess;
import app.callback.lights.rules.RuleOwner;
import app.callback.lights.ui.Candidate;
import app.callback.lights.ui.KeypadTyping;
import app.callback.lights.ui.Session;
import app.callback.lights.ui.UiAccess;
import app.callback.lights.ui.pages.NotificationsPage;
import app.callback.lights.ui.pages.PagesAccess;
import app.callback.lights.ui.pages.PeoplePage;
import app.callback.lights.updates.Updates;
import app.callback.lights.updates.UpdatesAccess;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.shadows.ShadowToast;

/**
 * What the activity works out itself: versions, updates, tweaks, the battery, the list of apps and typing. Nothing
 * here looks at a page.
 */
@RunWith(RobolectricTestRunner.class)
public class MainLogicTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();

  private Main main;

  // ---- the app's classes, in one place ----

  private Main main() {
    if (main == null) {
      main = Robolectric.buildActivity(Main.class).setup().get();
      ShadowSystemClock.advanceBy(Duration.ofSeconds(2));
    }
    return main;
  }

  private Session session() { return main().navigator.session; }
  private Updates updater() { return session().updates; }
  private static boolean newer(String a, String than) { return UpdatesAccess.isNewer(a, than); }
  private static String redirect(String to) { return UpdatesAccess.fromLink(to); }
  private boolean canNotify(String pkg) { return UiAccess.canNotify(phone.context().getPackageManager(), pkg); }

  private static String rows(List<RuleOwner> l) {
    return l.stream().map(e -> e.key + " / " + e.name).collect(Collectors.joining("\n"));
  }

  private static String list(List<Candidate> l) {
    return l.stream().map(e -> e.key + " / " + e.name + " / " + e.reason).collect(Collectors.joining("\n"));
  }

  private String downloads() {
    return updater().downloads().stream().map(d -> d.title + " / " + d.link + " / " + d.hint)
      .collect(Collectors.joining("\n"));
  }

  private String updates() { return updater().summary(); }
  private String keypad() { return Tweaks.KEYPAD_NAMES[session().tweaks.keypadLight()]; }
  private String sound() { return Tweaks.SOUND_NAMES[session().tweaks.sound()]; }
  private void tweak(int row, int d) { PagesAccess.tweak(main().navigator, row, d); }

  private String apps() {
    session().apps.load();
    return rows(session().apps.rows());
  }

  private String more() {
    session().apps.load();
    return list(session().apps.unlisted());
  }

  private SharedPreferences.Editor prefs() { return phone.context().getSharedPreferences("lights", 0).edit(); }
  private SharedPreferences updatePrefs() { return phone.context().getSharedPreferences("updates", 0); }

  private String file(String name) throws Exception {
    return new String(Files.readAllBytes(phone.file(name).toPath()), "UTF-8");
  }

  private String version() throws Exception {
    return phone.context().getPackageManager().getPackageInfo("app.callback.lights", 0).versionName;
  }

  // ---- versions ----

  @Test public void newerVersions() {
    assertTrue(newer("2.0.1", "2.0.0"));
    assertTrue(newer("2.1", "2.0.9"));
    assertTrue(newer("2.0.10", "2.0.9"));
    assertTrue(newer("10", "9.9"));
    assertTrue(newer("2.0.1", "2.0"));
    assertTrue(newer("1", ""));
    assertTrue(newer("1.9.3", "1"));
    assertFalse(newer("2.0", "2.0.0"));
    assertFalse(newer("2.0.0", "2.0"));
    assertFalse(newer("2.0", "2.0.1"));
    assertFalse(newer("1.9", "2.0"));
    assertFalse(newer("", "1"));
    assertFalse(newer("", ""));
    assertFalse(newer("0", ""));
    assertFalse("what is no number is 0", newer("x", "0"));
    assertTrue(newer("1.0", "x"));
  }

  @Test public void numbers() {
    assertEquals(12, UpdatesAccess.number("12"));
    assertEquals(7, UpdatesAccess.number(" 07 "));
    assertEquals(-1, UpdatesAccess.number("-1"));
    for (String s : new String[]{"", "x", "1a", "1.0", "99999999999"}) assertEquals(s, 0, UpdatesAccess.number(s));
  }

  @Test public void theVersionInALink() {
    assertEquals("1.9.3", redirect("https://github.com/x/y/releases/tag/v1.9.3"));
    assertEquals("2.0", redirect("https://github.com/x/y/releases/tag/2.0"));
    assertEquals("12", redirect("/tag/v12"));
    for (String bad : new String[]{null, "", "https://github.com/x/y/releases", "https://github.com/tag/",
      "https://github.com/tag/v", "https://github.com/tag/v1.", "https://github.com/tag/v1.0-beta",
      "https://github.com/tag/v1.0/", "https://github.com/tag/vv1", "https://github.com/tag/1.0?x=1"}) {
      assertNull(bad, redirect(bad));
    }
  }

  @Test public void durations() {
    assertEquals("0 min", HelperAccess.duration(0));
    assertEquals("0 min", HelperAccess.duration(59));
    assertEquals("1 min", HelperAccess.duration(60));
    assertEquals("59 min", HelperAccess.duration(3599));
    assertEquals("1 h 0 min", HelperAccess.duration(3600));
    assertEquals("25 h 1 min", HelperAccess.duration(25 * 3600 + 119));
    assertEquals("0 min", HelperAccess.duration(-1));
  }

  // ---- updates ----

  /** Asked just now, so that opening Lights does not ask again. */
  private void latest(String v) {
    updatePrefs().edit().putBoolean("on", true).putLong("checked", System.currentTimeMillis())
      .putString("latest", v).commit();
  }

  private static final String RELEASE = "https://github.com/hozemigel/callback-lights/releases/latest";
  private static final String SEPARATE = "\nSeparate files / " + RELEASE + " / Not recommended. Opens GitHub";

  @Test public void updatesOff() {
    latest("999.1");
    updatePrefs().edit().putBoolean("on", false).commit();
    assertEquals("Off. GitHub is not asked", updates());
    assertEquals("", downloads());
  }

  @Test public void updatesForTheAppAlone() {
    latest("999.1");
    assertEquals("Lights 999.1 is out / " + RELEASE + "/download/lights.apk / Press OK to download" + SEPARATE,
      downloads());
    assertEquals("Lights 999.1 is out", updates());
  }

  @Test public void updatesWithTheHelper() throws Exception {
    latest("999.1");
    phone.helper("helper", version());
    String both = "Lights 999.1 is out / " + RELEASE
      + "/download/lights-helper.rpm / Press OK to download app and helper" + SEPARATE;
    assertEquals(both, downloads());
    phone.helper("helper", "999.1");
    assertEquals("only the app is old",
      "Lights 999.1 is out / " + RELEASE + "/download/lights.apk / Press OK to download" + SEPARATE, downloads());
    latest(version());
    assertEquals("", downloads());
    phone.helper("helper", "1");
    assertEquals("only the helper is old", both.replace("999.1", version()), downloads());
  }

  @Test public void updatesInWords() throws Exception {
    latest("");
    assertEquals("On", updates());
    updatePrefs().edit().putBoolean("failed", true).commit();
    assertEquals("Could not check", updates());
    latest(version());
    // The last answer still counts after a check that failed.
    assertEquals("Up to date", updates());
    UpdatesAccess.startCheck(updater());
    assertEquals("Checking...", updates());
    ShadowSystemClock.advanceBy(Duration.ofMillis(1199));
    assertEquals("Checking...", updates());
    ShadowSystemClock.advanceBy(Duration.ofMillis(1));
    assertEquals("Up to date", updates());
  }

  /** Without internet, as here, the time of the check is not kept: the next look at Lights asks again. */
  @Test public void aCheckThatFails() throws Exception {
    updater().checkNow();
    assertFalse("off: it does not ask", UpdatesAccess.isChecking(updater()));
    updatePrefs().edit().putBoolean("on", true).putString("latest", "1.0").commit();
    updater().checkDaily();
    for (int i = 0; i < 1000 && UpdatesAccess.isChecking(updater()); i++) Thread.sleep(10);
    assertFalse(UpdatesAccess.isChecking(updater()));
    assertTrue(updatePrefs().getBoolean("failed", false));
    assertEquals("1.0", updatePrefs().getString("latest", null));
    assertFalse(updatePrefs().contains("checked"));
  }

  @Test public void asksOnceADay() {
    main();
    long now = System.currentTimeMillis(), day = 24 * 3600 * 1000L;
    updatePrefs().edit().putBoolean("on", true).putLong("checked", now - day + 60000).commit();
    updater().checkDaily();
    assertFalse(UpdatesAccess.isChecking(updater()));
    assertFalse(updatePrefs().contains("failed"));
  }

  @Test public void aHelperFromBeforeTheApp() throws Exception {
    assertFalse("no helper", updater().isHelperBehindApp());
    phone.helper("helper", "1");
    assertTrue(updater().isHelperBehindApp());
    phone.helper("helper", "");
    assertTrue(updater().isHelperBehindApp());
    phone.helper("helper", version());
    assertFalse(updater().isHelperBehindApp());
    phone.helper("helper", "999");
    assertFalse(updater().isHelperBehindApp());
  }

  // ---- tweaks ----

  @Test public void keypadLightAsTheHelperLeftIt() {
    assertEquals("nothing chosen", "Full", keypad());
    phone.helper("keypad-switch", "off");
    assertEquals("Off", keypad());
    phone.helper("keypad-switch", "on");
    assertEquals("Full", keypad());
    TestPhone.write(phone.file("keypad-light"), "10 123");
    phone.helper("keypad-light", "10 123");
    assertEquals("10 %", keypad());
    phone.helper("keypad-light", "no 10 123");
    assertEquals("10 %", keypad());
    phone.helper("keypad-switch", "off");
    assertEquals("switched off in the phone's Settings", "Off", keypad());
    TestPhone.write(phone.file("keypad-light"), "50 124");
    assertEquals("the helper has not done it yet", "50 %", keypad());
    TestPhone.write(phone.file("keypad-light"), "off 125");
    assertEquals("Off", keypad());
    phone.helper("keypad-switch", "on");
    phone.helper("keypad-light", "off 125");
    assertEquals("switched on again in Settings", "Full", keypad());
    TestPhone.write(phone.file("keypad-light"), "7 126");
    assertEquals("not a choice", "Off", keypad());
    phone.helper("keypad-light", "7 126");
    assertEquals("Full", keypad());
  }

  @Test public void turnsTheKeypadLight() throws Exception {
    tweak(0, 1);
    assertFalse("a helper that cannot dim", phone.file("keypad-light").exists());
    phone.helper("keypad-switch", "on");
    String[] names = {"Off", "2 %", "5 %", "10 %", "25 %", "50 %", "Full"},
      words = {"off", "2", "5", "10", "25", "50", "full"};
    for (int i = 0; i < 7; i++) {
      tweak(0, 1);
      assertTrue(file("keypad-light"), file("keypad-light").matches(words[i] + " \\d+\n"));
      assertEquals(names[i], keypad());
    }
    tweak(0, -1);
    assertEquals("50 %", keypad());
  }

  @Test public void turnsTheSound() throws Exception {
    assertEquals("Auto", sound());
    tweak(1, 1);
    assertEquals("speaker\n", file("sound"));
    assertEquals("Speaker", sound());
    tweak(1, 1);
    assertEquals("bluetooth\n", file("sound"));
    assertEquals("Bluetooth", sound());
    tweak(1, 1);
    assertEquals("auto\n", file("sound"));
    tweak(1, -1);
    assertEquals("bluetooth\n", file("sound"));
    TestPhone.write(phone.file("sound"), "tape");
    assertEquals("Auto", sound());
  }

  @Test public void switchesWifiAndTheBlueLight() throws Exception {
    assertEquals("", HelperAccess.chosenWifi(phone.context()));
    tweak(2, 1);
    assertEquals("off\n", file("wifi-ipv6"));
    tweak(2, 1);
    assertEquals("on\n", file("wifi-ipv6"));
    tweak(2, -1);
    assertEquals("off\n", file("wifi-ipv6"));
    assertFalse(session().tweaks.isBlueLightOn());
    tweak(3, 1);
    assertEquals("on\n", file("blue-light"));
    assertTrue(session().tweaks.isBlueLightOn());
    tweak(3, -1);
    assertEquals("off\n", file("blue-light"));
    assertFalse(session().tweaks.isBlueLightOn());
  }

  @Test public void saysWhenATweakCouldNotBeSaved() {
    phone.helper("keypad-switch", "on");
    String[] files = {"keypad-light", "sound", "wifi-ipv6", "blue-light"};
    for (int i = 0; i < 4; i++) {
      assertTrue(phone.file(files[i]).mkdir());
      tweak(i, 1);
      assertEquals(files[i], i + 1, ShadowToast.shownToastCount());
      assertEquals("Could not save", ShadowToast.getTextOfLatestToast());
    }
  }

  @Test public void whereSoundGoes() {
    String[][] routes = {{"bluetootha2dp", "Bluetooth"}, {"speaker", "Speaker"}, {"headset", "Headphones"},
      {"headphone", "Headphones"}, {"earpiece", "Earpiece"}, {"speaker2", "speaker2"}, {"", ""}};
    for (String[] r : routes) {
      phone.helper("route", r[0]);
      assertEquals(r[1], session().tweaks.soundRoute());
    }
    assertFalse(session().tweaks.isBluetoothMissing());
    phone.helper("bluetooth", "no");
    assertTrue(session().tweaks.isBluetoothMissing());
    phone.helper("bluetooth", "yes");
    assertFalse(session().tweaks.isBluetoothMissing());
  }

  // ---- battery ----

  @Test public void current() {
    assertEquals(0, Battery.milliamps());
    String[][] values = {{"-123999", "123"}, {"999", "0"}, {"1500000", "1500"}, {"x", "0"}, {"9999999999", "0"}};
    for (String[] v : values) {
      phone.battery("current_now", v[0]);
      assertEquals(v[0], Integer.parseInt(v[1]), Battery.milliamps());
    }
  }

  @Test public void power() {
    phone.battery("current_now", "1500000");
    assertEquals("1500 mA", Battery.chargingSpeed());
    phone.battery("voltage_now", "4200000");
    assertEquals("6.3 W", Battery.chargingSpeed());
    phone.battery("voltage_now", "");
    assertEquals("1500 mA", Battery.chargingSpeed());
    phone.battery("voltage_now", "0");
    assertEquals("0.0 W", Battery.chargingSpeed());
  }

  @Test public void temperature() {
    assertEquals(-99, Battery.temperature());
    String[][] values = {{"314", "31"}, {"315", "32"}, {"-4", "0"}, {"-55", "-5"}, {"x", "-99"}};
    for (String[] v : values) {
      phone.battery("temp", v[0]);
      assertEquals(v[0], Integer.parseInt(v[1]), Battery.temperature());
    }
  }

  @Test public void whatTheHelperCounted() {
    assertEquals("{}", HelperAccess.batteryStats(phone.context()).toString());
    phone.helper("battery-stats", "time=60 awake=5 bad=x =3 alone a==4 neg=-1 time2=1=2 big=99999999999");
    assertEquals("{awake=5, neg=-1, time=60}",
      new TreeMap<>(HelperAccess.batteryStats(phone.context())).toString());
  }

  @Test public void asksForNumbersEveryFiveSeconds() throws Exception {
    main();
    ShadowSystemClock.advanceBy(Duration.ofSeconds(5));
    session().battery.requestStats();
    String first = file("battery-ask");
    assertTrue(first, first.matches("\\d+\n"));
    ShadowSystemClock.advanceBy(Duration.ofMillis(4999));
    session().battery.requestStats();
    assertEquals(first, file("battery-ask"));
    ShadowSystemClock.advanceBy(Duration.ofMillis(1));
    session().battery.requestStats();
    assertEquals(Long.parseLong(first.trim()) + 5000 + "\n", file("battery-ask"));
  }

  // ---- the list of apps ----

  private void install(String pkg, String name, int target, boolean system, String... permissions) {
    PackageInfo p = new PackageInfo();
    p.packageName = pkg;
    p.requestedPermissions = permissions.length == 0 ? null : permissions;
    ApplicationInfo a = p.applicationInfo = new ApplicationInfo();
    a.packageName = pkg;
    a.name = name;
    a.nonLocalizedLabel = name;
    a.targetSdkVersion = target;
    a.flags = system ? ApplicationInfo.FLAG_SYSTEM : 0;
    shadowOf(phone.context().getPackageManager()).installPackage(p);
    ResolveInfo r = new ResolveInfo();
    r.activityInfo = new ActivityInfo();
    r.activityInfo.packageName = pkg;
    r.activityInfo.name = pkg + ".Main";
    r.activityInfo.applicationInfo = a;
    shadowOf(phone.context().getPackageManager())
      .addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), r);
  }

  @Test public void whoCanNotify() {
    install("a.old", "Old", 32, false);
    install("a.silent", "Silent", 33, false);
    install("a.other", "Other", 33, false, "android.permission.INTERNET");
    install("a.asks", "Asks", 34, false, "android.permission.INTERNET", "android.permission.POST_NOTIFICATIONS");
    assertTrue(canNotify("a.old"));
    assertFalse(canNotify("a.silent"));
    assertFalse(canNotify("a.other"));
    assertTrue(canNotify("a.asks"));
    assertTrue("not known", canNotify("a.gone"));
  }

  private static final String HELPER_FIRST = "! / Calls, SMS, charging\n", ADD_LAST = "\n+ / Add to list";

  @Test public void appsOnTheListAndTheRest() {
    install("a.zed", "zed", 30, false);
    install("a.bee", "Bee", 30, false);
    install("a.mail", "Mail", 30, false);
    install("a.gone", "Gone", 30, false);
    install("a.quiet", "Quiet", 34, false);
    install("a.proved", "Proved", 34, false);
    install("s.clock", "Clock", 30, true);
    install("s.phone", "Phone", 30, true);
    install("s.dumb", "dumb", 34, true);
    prefs().putString("r:a.mail", "1,1,1,1,1,1").putBoolean("s:a.proved", true).putBoolean("l:a.gone", false)
      .putBoolean("l:s.phone", true).commit();
    assertEquals(
      HELPER_FIRST + "a.mail / Mail\na.bee / Bee\ns.phone / Phone\na.proved / Proved\na.zed / zed" + ADD_LAST,
      apps());
    assertEquals(
      "s.clock / Clock / System app\ns.dumb / dumb / No notifications\n"
        + "a.gone / Gone / Removed\na.quiet / Quiet / No notifications",
      more());
  }

  @Test public void theHelpersEventsComeFirstWithTheirPeople() {
    install("a.bee", "Bee", 30, false);
    phone.helper("helper", "1");
    prefs().putString("n:@call/Zed", "Zed").putString("n:@call/Ann", "Ann").putString("n:a.bee/7", "Mia")
      .putBoolean("l:@low", false).commit();
    assertEquals(
      "@call / Calls\n@call/Ann / Ann\n@call/Zed / Zed\n@missed / Missed call\n@sms / SMS\n"
        + "@charge / Charging\n@full / Battery full\na.bee / Bee\na.bee/7 / Mia"
        + ADD_LAST,
      apps());
    assertEquals("@low / Battery low / Removed", more());
  }

  // ---- picking a person ----

  /** On the page where a person is picked for this app; those found are in chats. */
  private void people(String pkg) {
    NotificationsPage.open(main().navigator, pkg);
    main().navigator.page().ok();
    PeoplePage.open(main().navigator);
  }

  private PeoplePage page() { return (PeoplePage) main().navigator.page(); }
  private String found() { return list(PagesAccess.matching(page())); }
  private void type(String s) { PagesAccess.type(page(), s); }
  private void press(int digit, long when) { typing.press(digit, when); }
  private KeypadTyping typing = new KeypadTyping();

  @Test public void peopleWhoWroteThenContacts() {
    install("a.bee", "Bee", 30, false);
    AddressBook.install().add("Ann", "1").add("Mia", "2").add("Zed", "3").add("Has", "4");
    prefs().putString("n:a.bee/9", "Has").putString("n:a.bee/Named", "Named").commit();
    RecentChatsAccess.chats.put("a.bee/1", "Old");
    RecentChatsAccess.chats.put("other/1", "Other");
    RecentChatsAccess.chats.put("a.bee/2", "Mia");
    RecentChatsAccess.chats.put("a.bee/9", "Has");
    RecentChatsAccess.chats.put("a.bee/5", "Named");
    people("a.bee");
    assertEquals(
      "a.bee/2 / Mia / Wrote recently\na.bee/1 / Old / Wrote recently\n"
        + "a.bee/Ann / Ann / Contact\na.bee/Zed / Zed / Contact",
      found());
  }

  @Test public void typesWithTheNumberKeys() {
    main();
    press(2, 1000);
    assertEquals("a", typing.text());
    press(2, 1999);
    assertEquals("b", typing.text());
    press(2, 2500);
    assertEquals("c", typing.text());
    press(2, 3000);
    assertEquals("2", typing.text());
    press(2, 3500);
    assertEquals("around again", "a", typing.text());
    press(2, 4500);
    assertEquals("a second later is a new letter", "aa", typing.text());
    press(3, 4501);
    assertEquals("aad", typing.text());
    press(0, 4502);
    assertEquals("aad ", typing.text());
    press(1, 4503);
    press(1, 4504);
    assertEquals("aad 1", typing.text());
    typing.erase();
    assertEquals("aad ", typing.text());
    press(1, 4505);
    assertEquals("aad 1", typing.text());
    String first = "", last = "";
    for (int k = 0; k < 10; k++) {
      typing = new KeypadTyping();
      press(k, 0);
      first += typing.text();
      while (true) {
        String s = typing.text();
        press(k, 0);
        if (k == 1 || first.charAt(k) == typing.text().charAt(0)) {
          last += s;
          break;
        }
      }
    }
    assertEquals(" 1adgjmptw", first);
    assertEquals("0123456789", last);
  }

  @Test public void typingFindsPeople() {
    install("a.bee", "Bee", 30, false);
    AddressBook.install().add("Ann Lee", "1").add("Bob", "2").add("Lena", "3");
    people("a.bee");
    type("le");
    assertEquals("a.bee/Ann Lee / Ann Lee / Contact\na.bee/Lena / Lena / Contact", found());
    type("x");
    assertEquals("", found());
    page().change(1);
    assertEquals("nobody to go to", 0, UiAccess.selected(page()));
  }

  @Test public void goesFromLetterToLetter() {
    install("a.bee", "Bee", 30, false);
    AddressBook.install().add("Ann", "1").add("abe", "2").add("Bob", "3").add("Cat", "4").add("Cid", "5");
    RecentChatsAccess.chats.put("a.bee/1", "Amy");
    people("a.bee"); // Amy who wrote, then abe Ann Bob Cat Cid
    String at = "";
    for (int i = 0; i < 5; i++) {
      at += UiAccess.selected(page());
      page().change(1);
    }
    assertEquals("01340", at);
    UiAccess.select(page(), 0);
    at = "";
    for (int i = 0; i < 5; i++) {
      page().change(-1);
      at += UiAccess.selected(page());
    }
    assertEquals("43104", at);
  }

  @Test public void aPersonStartsWithTheRuleOfTheApp() {
    install("a.bee", "Bee", 30, false);
    prefs().putString("r:a.bee", "5,2,3,0,2,0").commit();
    RecentChatsAccess.chats.put("a.bee/7", "Mia");
    people("a.bee");
    PagesAccess.add(page(), 1); // there is no second one
    SharedPreferences p = phone.context().getSharedPreferences("lights", 0);
    assertFalse(p.contains("r:a.bee/7"));
    PagesAccess.add(page(), 0);
    assertEquals("the same, but on", "5,2,3,0,2,1", p.getString("r:a.bee/7", null));
    assertEquals("Mia", p.getString("n:a.bee/7", null));
    assertEquals("5,2,3,0,2,0", p.getString("r:a.bee", null));
  }
}
