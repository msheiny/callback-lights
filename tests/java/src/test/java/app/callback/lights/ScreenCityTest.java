package app.callback.lights;

import static org.junit.Assert.*;

import java.util.StringJoiner;
import org.junit.Test;
import org.robolectric.annotation.Config;

/** The search for a city: typing on the number keys, and the answers of open-meteo.com. */
public class ScreenCityTest extends ScreenCase {
  private static String city(String name, double lat, double lon, String region, String country, String code) {
    return "{\"name\":\"" + name + "\",\"latitude\":" + lat + ",\"longitude\":" + lon + ",\"admin1\":\"" + region
      + "\",\"country\":\"" + country + "\",\"country_code\":\"" + code + "\",\"feature_code\":\"PPL\"}";
  }

  private static String results(String... cities) { return "{\"results\":[" + String.join(",", cities) + "]}"; }

  private static final String SOME = results(
    city("Boston", 42.35843, -71.05977, "Massachusetts", "United States", "US"),
    city("Boston", 52.97633, -0.02664, "England", "United Kingdom", "GB"),
    city("Bolzano", 46.49067, 11.33982, "Bolzano", "Italy", "IT"));

  /** No city chosen yet: OK on Weather leads right to the search. */
  private void search() {
    helper(VERSION);
    front();
    open("ok up ok");
  }

  /** The search starts once nothing was typed for a moment. */
  private void answered() {
    after(800);
    until("an answer", () -> !texts().contains("Searching..."));
  }

  @Test public void empty() {
    search();
    golden("city-empty");
    assertEquals(-1, redrawnAfter());
  }

  @Test public void oneLetter() {
    search();
    press("m");
    golden("city-one-letter");
    after(2000);
    assertEquals("[]", internet.asked.toString());
  }

  @Test public void searching() {
    internet.body = SOME;
    internet.hold();
    search();
    press("b o");
    after(100);
    golden("city-searching");
    after(650);
    assertEquals("[]", internet.asked.toString());
    after(60);
    until("a request", () -> !internet.asked.isEmpty());
    assertEquals(
      "[GET https://geocoding-api.open-meteo.com/v1/search?count=20&language=en&format=json&name=bo as Lights]",
      internet.asked.toString());
    shows("Searching...");
    internet.release();
    answered();
    golden("city-found");
  }

  /** Beside the arc there is less room for what was typed. */
  @Test public void longText() {
    internet.body = "{}";
    search();
    press("s t r a t f o r d 0 u p o n 0 a v o n 0 i n 0 e n g l a n d");
    golden("city-long-searching");
    answered();
    golden("city-long");
    assertTrue(internet.asked.get(0).contains("&name=stratford+upon+avon+in+england as "));
  }

  @Test public void nothingFound() {
    internet.body = "{\"generationtime_ms\":0.5}";
    search();
    press("x x");
    answered();
    golden("city-none");
  }

  @Test public void noInternet() {
    search();
    press("b o");
    answered();
    golden("city-lost");
    internet.body = SOME;
    press("s");
    hides("Could not search");
    answered(); // asks again
    shows("Boston / Massachusetts, United States");
  }

  @Test public void aPageThatIsNoAnswer() {
    internet.body = "<html>Log in to this Wi-Fi</html>";
    search();
    press("b o");
    answered();
    shows("Could not search.");
  }

  @Test public void manyResults() {
    StringJoiner all = new StringJoiner(",", "{\"results\":[", "]}");
    for (int i = 1; i <= 9; i++) all.add(city("Newtown " + i, i, i, "", "Country " + i, "GB"));
    internet.body = all.toString();
    search();
    press("n e");
    answered();
    assertEquals("Newtown 1, Country 1", selected());
    press("up");
    golden("city-scrolled");
    press("down");
    assertEquals("Newtown 1, Country 1", selected());
  }

  /** Typing on starts over: the answer to the shorter word is dropped, whenever it comes. */
  @Test public void typedOnMeanwhile() {
    internet.body = SOME;
    internet.hold();
    search();
    press("b o");
    after(800);
    until("a request", () -> internet.asked.size() == 1);
    press("l");
    shows("Searching...");
    internet.release();
    after(500);
    shows("Searching...");
    hides("Boston /");
    after(300);
    until("the second request", () -> internet.asked.size() == 2);
    assertTrue(internet.asked.get(1).endsWith("&name=bol as Lights"));
    answered();
    shows("Bolzano / Italy");
  }

  @Test public void typingFastAsksOnce() {
    internet.body = SOME;
    search();
    for (String k : new String[]{"b", "o", "l"}) {
      press(k);
      after(700);
    }
    assertEquals("[]", internet.asked.toString());
    answered();
    assertEquals(1, internet.asked.size());
  }

  @Test public void leavingStopsTheSearch() {
    internet.body = SOME;
    search();
    press("b o back back back");
    assertEquals("Front screen", title());
    after(2000);
    assertEquals("[]", internet.asked.toString());
  }

  /** The first city loses its region: the file had an empty line for it already, and that stays the first. */
  @Test public void picking() {
    internet.body = SOME;
    search();
    press("b o");
    answered();
    press("ok");
    assertEquals("Front screen [Back|Help] Weather, Boston", where());
    String file = state().get("front");
    assertTrue(file,
      file.endsWith("\nplace=" + BOSTON + "\ncity=" + BOSTON + "\nplaces=" + BOSTON + "\nwhere=\n"));
    press("ok down ok b o");
    answered();
    tap(160, 170); // a second one, by touch
    assertEquals("Front screen [Back|Help] Weather, Bolzano", where());
    file = state().get("front");
    assertTrue(file, file.endsWith("\nplace=Bolzano|46.49|11.34\ncity=Bolzano|46.49|11.34\nplaces=" + BOSTON
      + ";Bolzano|46.49|11.34\nwhere=;Italy\n"));
  }

  /** Without a file from before, the region stays. */
  @Test public void pickingTheVeryFirst() {
    internet.body = SOME;
    helper(VERSION);
    open("ok up ok b o");
    answered();
    press("ok");
    assertTrue(state().get("front").endsWith("\nplaces=" + BOSTON + "\nwhere=Massachusetts, United States\n"));
  }

  /** The same city again only becomes the one that shows. */
  @Test public void pickingOneThatIsThere() {
    internet.body = SOME;
    helper(VERSION);
    front("place=" + OSLO, "city=" + OSLO, "places=" + BOSTON + ";" + OSLO, "where=USA;Norway");
    open("ok up ok down ok b o");
    answered();
    press("ok");
    assertTrue(state().get("front").endsWith(
      "\nplace=" + BOSTON + "\ncity=" + BOSTON + "\nplaces=" + BOSTON + ";" + OSLO + "\nwhere=USA;Norway\n"));
  }

  /** As in an old text message: the same key again gives the next letter, unless a second has passed. */
  @Test public void typing() {
    search();
    String[][] steps = {{"2", "A"}, {"2", "B"}, {"2", "C"}, {"2", "2"}, {"2", "A"}, {"6", "Am"}, {"6", "An"},
      {"3", "And"}, {"back", "An"}, {"3", "And"}, {"0", "And "}, {"0", "And0"}, {"1", "And01"}, {"1", "And01"},
      {"7", "And01p"}, {"8", "And01pt"}, {"9", "And01ptw"}, {"4", "And01ptwg"}, {"5", "And01ptwgj"},
      {"del", "And01ptwg"}, {"4", "And01ptwgg"}, {"x", "And01ptwggx"}, {"x", "And01ptwggxx"}};
    for (String[] s : steps) {
      press(s[0]);
      String cursor = s[0].matches("[0-9]") ? "" : "|";
      assertEquals(s[0], "Search: " + s[1] + cursor, title());
    }
  }

  @Test public void theNextLetterAfterAMoment() {
    search();
    press("2");
    after(950);
    assertEquals("Search: A", title());
    press("2");
    assertEquals("Search: B", title());
    after(1000);
    assertEquals("Search: B|", title()); // the cursor: a new letter can come
    press("2");
    assertEquals("Search: Ba", title());
    press("back 2"); // the letter after an erased one is a new one too
    assertEquals("Search: Ba", title());
    after(5000);
    assertEquals("Search: Ba|", title());
  }

  @Test public void theCursorComesByItself() {
    search();
    press("2");
    assertTrue(draw().contains("\"Search: A\""));
    after(900);
    redrawn();
    after(100);
    assertTrue(redrawn());
  }

  @Test public void aHeldKeyTypesOnce() {
    search();
    hold("2");
    assertEquals("Search: A", title());
    hold("m");
    assertEquals("Search: Am|", title());
    press("n");
    hold("del"); // but erasing goes on
    assertEquals("Type your city [Back|] no row, Type its first letters, as in an old", where());
  }

  @Config(sdk = 34)
  @Test public void keysAndTouch() {
    table(this::search).everyKey().keys("m back", "m back back", "m del", "m menu")
      .taps(160, 100, 100, 384, 170, 384).golden("city-keys-empty");
    table(() -> {
      helper(VERSION);
      threeCities();
      open("ok up ok menu down down ok");
    }).keys("back", "m back").golden("city-keys-more");
    internet.body = SOME;
    table(() -> {
      search();
      press("b o");
      answered();
    }).keys("up", "down", "left", "right", "ok", "menu", "back", "2", "0", "del", "volume", "down ok",
      "down down down", "back back back").taps(160, 47, 160, 103, 160, 213, 160, 215, 100, 384, 170, 384)
      .golden("city-keys-found");
  }
}
