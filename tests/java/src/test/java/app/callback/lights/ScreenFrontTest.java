package app.callback.lights;

import static org.junit.Assert.*;

import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

/** The Front screen page, its help and the list of cities. */
public class ScreenFrontTest extends ScreenCase {
  /** Rows of the page. */
  private static final String[] TO_ROW = {"", "down", "down down", "down down down", "up up", "up"};

  /** Opens the page with this row selected. */
  private void page(int row) { open("ok " + TO_ROW[row]); }

  @Test public void withoutTheHelper() {
    open("ok");
    golden("front-no-helper");
    assertEquals(1000, redrawnAfter());
  }

  @Test public void withAnOldHelper() {
    helper("1");
    open("ok");
    golden("front-old-helper");
    assertEquals(1000, redrawnAfter());
  }

  @Test public void offAtFirst() {
    helper(VERSION);
    open("ok");
    golden("front-off");
    assertEquals(-1, redrawnAfter());
  }

  @Test public void eachRowWhileOn() {
    helper(VERSION);
    threeCities();
    for (int i = 0; i < 6; i++) {
      page(i);
      golden("front-on-" + new String[]{"screen", "signal", "apps", "names", "message", "weather"}[i]);
      close();
    }
  }

  /** The other choice on each row, with its own small picture. */
  @Test public void eachRowTheOtherWay() {
    helper(VERSION);
    front("signal=hidden", "apps=org.mail", "names=hidden", "message=dark", "city=" + OSLO, "places=" + OSLO,
      "where=Norway");
    for (int i = 0; i < 6; i++) {
      page(i);
      golden("front-other-" + new String[]{"screen", "signal", "apps", "names", "message", "weather"}[i]);
      close();
    }
  }

  @Test public void theMessagePicture() {
    helper(VERSION);
    front("names=hidden");
    page(4);
    golden("front-message-hidden"); // lights up, without names
  }

  @Test public void weatherWithoutACity() {
    helper(VERSION);
    front();
    page(5);
    golden("front-weather-none");
  }

  @Test public void weatherWhileOff() {
    helper(VERSION);
    threeCities();
    phone.helper("front", "failed 7");
    page(5);
    golden("front-weather-failed");
  }

  @Test public void itTurnedItselfOff() {
    helper(VERSION);
    front();
    phone.helper("front", "failed 7");
    open("ok");
    golden("front-failed");
    phone.helper("front", "old 7");
    golden("front-old-system");
    press("ok"); // tries once more
    assertTrue(state().get("front").contains("view=on"));
    shows("Clock, messages, calls,");
  }

  @Test public void signalNeedsTheNewestHelper() {
    helper(OLDER);
    front();
    page(1);
    golden("front-signal-old-helper");
  }

  /** Everything the helper reads, in this order. */
  @Test public void theWholeFile() {
    helper(VERSION);
    installSome();
    access(true);
    lights().edit().putString("r:" + MAIL, "3,0,1,1,1").putInt("from", 22).putInt("to", 6).commit();
    open("ok");
    assertFalse(phone.file("front").exists());
    press("ok down ok down ok down ok down ok");
    assertEquals(
      "id=<now>\nview=on\nsignal=hidden\napps=@missed @sms com.whatsapp org.mail\nnames=hidden\n"
        + "message=dark\nquiet=22-6\nplace=\ncity=\nplaces=\nwhere=\n",
      state().get("front"));
    assertFalse(phone.file("front.new").exists());
  }

  @Test public void whenItCannotBeSaved() {
    helper(VERSION);
    open("ok");
    assertTrue(phone.file("front.new").mkdir());
    press("ok");
    assertEquals("Could not save", ShadowToast.getTextOfLatestToast());
    assertEquals("Front screen, On", selected()); // shown, but not kept
    press("back ok");
    assertEquals("Front screen, Off", selected());
  }

  /** The arc turns until the helper names the choice it carried out. */
  @Test public void waitsForTheHelper() {
    helper(VERSION);
    open("ok ok");
    after(500);
    golden("front-waiting");
    String id = readId();
    phone.helper("front", "on 1" + id);
    after(1000); // of another choice
    assertTrue(draw().contains("\narc "));
    phone.helper("front", "on " + id);
    draw();
    after(600);
    assertFalse(draw().contains("\narc "));
  }

  private String readId() {
    try {
      return java.nio.file.Files.readAllLines(phone.file("front").toPath()).get(0).substring(3);
    } catch (java.io.IOException e) {
      throw new AssertionError(e);
    }
  }

  /** The city's name below the sky: other letters without their marks, and only as much as fits. */
  @Test public void theCityInDots() {
    helper(VERSION);
    StringBuilder s = new StringBuilder();
    for (String city : new String[]{"Šibenik", "Łódź", "Ærøskøbing", "Œuilly", "São Paulo", "Aix-en-Provence",
      "San Francisco", "Llanfairpwllgwyngyll", "St. John's 24", "東京"}) {
      front("place=" + city + "|1|2", "city=" + city + "|1|2", "places=" + city + "|1|2");
      page(5);
      s.append(city).append('\n');
      for (String line : draw().split("\n")) {
        if (!line.startsWith("bitmap ") || !line.contains(",8 to=")) continue;
        s.append("  ").append(line.replaceFirst(".* from=", "from=")).append('\n');
      }
      close();
    }
    ScreenGoldens.check("front-city-letters", s.toString());
  }

  /** The front screen shows the weather first while it is being chosen: a time in the file show, else nothing. */
  @Test public void showsTheWeatherWhileChoosing() {
    helper(VERSION);
    threeCities();
    open("");
    assertEquals("", show());
    press("ok");
    assertEquals("", show());
    press("up");
    assertEquals("<now>\n", show()); // the row Weather
    press("ok");
    assertEquals("<now>\n", show()); // the cities
    press("back up");
    assertEquals("", show());
    press("down");
    assertEquals("<now>\n", show());
    controller.pause();
    assertEquals("", show());
    controller.resume();
    draw();
    assertEquals("<now>\n", show());
    press("right right right");
    assertEquals("Weather, Off", selected());
    assertEquals("", show());
    press("left");
    assertEquals("<now>\n", show());
    press("down ok up");
    assertEquals("", show()); // the front screen is off now
  }

  /** The file is written when that changes, not on each drawing: the helper acts on it. */
  @Test public void showIsWrittenOnce() {
    helper(VERSION);
    threeCities();
    page(5);
    TestPhone.write(phone.file("show"), "untouched");
    draw();
    after(5000);
    draw();
    assertEquals("untouched\n", show());
    press("up");
    assertEquals("", show());
  }

  private String show() { return state().get("show"); }

  @Test public void guide() {
    open("ok menu");
    for (int i = 0; i < 5; i++) {
      golden("guide-" + i);
      press("down");
    }
    assertEquals("Clock", texts().split(" / ")[0]); // round again
  }

  @Test public void cities() {
    helper(VERSION);
    front("place=" + OSLO, "city=" + OSLO, "places=" + ZAGREB + ";" + OSLO, "where=;Norway");
    page(5);
    press("ok");
    golden("cities-two");
    press("down");
    golden("cities-add");
    close();
    threeCities();
    page(5);
    press("ok");
    golden("cities-three");
    close();
    front("city=" + ZAGREB, "places=" + ZAGREB, "where="); // the weather is off
    page(5);
    press("ok");
    assertEquals("Weather [Back|Remove] Zagreb", where().replaceAll(", $", ""));
  }

  /** From before there could be more than one city: only place and city are there. */
  @Test public void theOnlyCityOfAnOldFile() {
    helper(VERSION);
    TestPhone.write(phone.file("front"), "id=7\nview=on\nplace=" + ZAGREB + "\ncity=" + ZAGREB);
    phone.helper("front", "on 7");
    page(5);
    press("ok");
    shows("Zagreb / Shows first / Add a city");
  }

  @Test public void removingCities() {
    helper(VERSION);
    threeCities();
    page(5);
    press("ok menu"); // the one that shows
    assertEquals("Weather [Back|Remove] Oslo, Shows first, Norway", where());
    press("down menu"); // the last one
    assertEquals("Weather [Back|Remove] Oslo, Shows first, Norway", where());
    press("down menu"); // on Add a city: nothing
    assertEquals("Weather [Back|] Add a city, Up to three", where());
    press("up menu");
    assertEquals("Front screen [Back|Help] Weather, Off", where());
    assertTrue(state().get("front").endsWith("place=\ncity=\nplaces=\nwhere=\n"));
  }

  @Test public void theHeldRightKeyRemovesOne() {
    helper(VERSION);
    threeCities();
    page(5);
    press("ok");
    hold("menu");
    shows("Oslo / Shows first, Norway / Boston");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    table(() -> open("ok")).everyKey().keys("ok back", "menu back")
      .taps(160, 45, 160, 47, 160, 381, 100, 384, 170, 384).golden("front-keys-no-helper");
    var t = table(() -> {
      helper(VERSION);
      threeCities();
      open("ok");
    }).everyKey();
    for (int i = 1; i < 6; i++)
      t.keys(TO_ROW[i] + " left", TO_ROW[i] + " right", TO_ROW[i] + " ok", TO_ROW[i] + " back");
    t.keys("up right right right", "up right right right right", "up left", "up left left", "down menu",
      "menu back");
    for (int i = 0; i < 6; i++) t.taps(150, 43 + i * 37, 250, 78 + i * 37, 100, 60 + i * 37);
    t.taps(250, 265, 160, 300, 100, 384, 170, 384).golden("front-keys");
    table(() -> {
      helper(VERSION);
      front();
      open("ok up");
    }).keys("left", "right", "ok", "ok back").taps(150, 230, 250, 230).golden("front-keys-no-city");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchOfTheGuide() {
    table(() -> open("ok menu")).everyKey().keys("down down down down", "down down down down down")
      .taps(160, 45, 160, 47, 160, 381, 100, 384, 170, 384).golden("guide-keys");
  }

  @Config(sdk = 34)
  @Test public void keysAndTouchOfTheCities() {
    table(() -> {
      helper(VERSION);
      threeCities();
      open("ok up ok");
    }).everyKey().keys("down ok", "down menu", "down down menu")
      .taps(5, 45, 5, 47, 315, 101, 160, 103, 160, 213, 160, 215, 100, 384, 170, 384).golden("cities-keys");
    table(() -> {
      helper(VERSION);
      front("place=" + OSLO, "city=" + OSLO, "places=" + OSLO, "where=Norway");
      open("ok up ok");
    }).keys("down", "down down", "down ok", "down menu", "menu", "down ok back").taps(160, 103, 160, 157, 160, 159)
      .golden("cities-keys-one");
  }
}
