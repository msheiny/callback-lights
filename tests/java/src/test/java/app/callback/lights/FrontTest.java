package app.callback.lights;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class FrontTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();

  private static final String NIS = "Niš|43.32|21.90", OSLO = "Oslo|59.91|10.75", RENO = "Reno|39.53|-119.81|F";

  // ---- the app's classes, in one place ----

  private Front load() { return Front.load(phone.context()); }

  private Front load(String... lines) {
    stored(lines);
    return load();
  }

  private boolean save(Front f) { return f.save(phone.context()); }
  private void changed() { Front.changed(phone.context()); }
  private boolean gaveUp(Front f) { return f.gaveUp(phone.context()); }
  private boolean old(Front f) { return f.old(phone.context()); }

  private static String parse(String json) throws JSONException {
    return Front.parseCities(json).stream().map(c -> String.join(" / ", c))
      .collect(Collectors.joining("\n"));
  }

  private static String choices(Front f) {
    return "on=" + f.on + " plain=" + f.plain + " mine=" + f.mine + " hidden=" + f.hidden
      + " dark=" + f.dark;
  }

  private static String words(Front f) {
    return "id=" + f.id + " apps=" + f.apps + " quiet=" + f.quiet + " place=" + f.place + " city=" + f.city;
  }

  /** Countries are in quotes, as they may be empty. */
  private static String places(Front f) {
    return f.places + " " + f.where.stream().map(w -> "'" + w + "'").collect(Collectors.joining(" "));
  }

  private static String weather(Front f) { return "place=" + f.place + " city=" + f.city; }

  private static Front with(String place, String city, String... places) {
    Front f = new Front();
    f.place = place;
    f.city = city;
    for (String p : places) {
      f.places.add(p);
      f.where.add("in " + p.charAt(0));
    }
    return f;
  }

  private void stored(String... lines) { TestPhone.write(phone.file("front"), String.join("\n", lines)); }

  private String stored() throws Exception {
    return new String(Files.readAllBytes(phone.file("front").toPath()), "UTF-8");
  }

  /** The line apps= after saving with only the apps that have lights. */
  private String mine() throws Exception {
    Front f = new Front();
    f.mine = true;
    assertTrue(save(f));
    return stored().split("\n")[3];
  }

  private SharedPreferences.Editor prefs() { return phone.context().getSharedPreferences("lights", 0).edit(); }

  // ---- loading and saving ----

  @Test public void startsWithTheseChoices() {
    Front f = load();
    assertEquals("on=false plain=false mine=false hidden=false dark=false", choices(f));
    assertEquals("id= apps=all quiet= place= city=", words(f));
    assertEquals("[] ", places(f));
  }

  @Test public void savesInThisOrder() throws Exception {
    Front f = new Front();
    f.on = true;
    long before = System.currentTimeMillis();
    assertTrue(save(f));
    long id = Long.parseLong(f.id);
    assertTrue(id >= before && id <= System.currentTimeMillis());
    assertEquals("id=" + id
      + "\nview=on\nsignal=shown\napps=all\nnames=shown\nmessage=lights\nquiet=23-7\nplace=\ncity=\nplaces=\nwhere=\n",
      stored());
    assertFalse(phone.file("front.new").exists());
  }

  @Test public void savesTheOtherSideOfEachChoice() throws Exception {
    prefs().putBoolean("quiet", false).commit();
    Front f = with(NIS, OSLO, NIS, OSLO);
    f.plain = f.mine = f.hidden = f.dark = true;
    f.where.add("left over");
    assertTrue(save(f));
    assertEquals("id=" + f.id
      + "\nview=off\nsignal=hidden\napps=@missed @sms com.whatsapp\nnames=hidden\nmessage=dark\nquiet=\nplace="
      + NIS + "\ncity=" + OSLO + "\nplaces=" + NIS + ";" + OSLO + "\nwhere=in N;in O\n", stored());
    Front g = load();
    assertEquals(choices(f), choices(g));
    assertEquals(words(f), words(g));
    assertEquals("[" + NIS + ", " + OSLO + "] 'in N' 'in O'", places(g));
  }

  @Test public void loadsAnyOrderAndSkipsWhatItDoesNotKnow() {
    Front f = load("", "where=Serbia", "no equals sign", "=nothing", "new=1", "places=" + NIS,
      "message=dark", "signal=hidden", "names=hidden", "apps=", "view=on", "id=a=b", "quiet=1-2");
    assertEquals("on=true plain=true mine=true hidden=true dark=true", choices(f));
    assertEquals("id=a=b apps= quiet=1-2 place= city=", words(f));
    assertEquals("[" + NIS + "] 'Serbia'", places(f));
  }

  @Test public void wordsItDoesNotKnowAreTheUsualChoice() {
    Front f = load("view=ON", "signal=x", "apps=all", "names=", "message=Dark ");
    assertEquals("on=false plain=false mine=false hidden=false dark=false", choices(f));
  }

  @Test public void everyPlaceHasACountryEvenIfEmpty() {
    assertEquals("[" + NIS + ", " + OSLO + "] 'Serbia' ''",
      places(load("places=" + NIS + ";" + OSLO, "where=Serbia")));
    assertEquals("[" + NIS + ", " + OSLO + "] '' 'Norway'",
      places(load("places=" + NIS + ";" + OSLO, "where=;Norway")));
    assertEquals("[" + NIS + "] ''", places(load("places=" + NIS)));
    assertEquals("more countries than places stay until saved", "[" + NIS + "] 'a' 'b' ''",
      places(load("places=" + NIS, "where=a;b;")));
  }

  @Test public void oneCityFromBeforeThereWerePlaces() {
    assertEquals("[" + NIS + "] ''", places(load("city=" + NIS)));
    assertEquals("[" + NIS + "] ''", places(load("city=" + NIS, "places=")));
    assertEquals("[" + OSLO + "] ''", places(load("city=" + NIS, "places=" + OSLO)));
  }

  @Test public void saysWhenItCouldNotSave() throws Exception {
    stored("id=1");
    assertTrue(phone.file("front.new").mkdir());
    assertFalse(save(new Front()));
    assertEquals("the old choice stays", "id=1\n", stored());

    assertTrue(phone.file("front.new").delete());
    assertTrue(phone.file("front").delete());
    TestPhone.write(new File(phone.file("front"), "x"), "a folder in its place");
    assertFalse(save(new Front()));
  }

  // ---- cities ----

  @Test public void turnsThroughTheCitiesAndOff() {
    Front f = with("", "", NIS, OSLO);
    f.turn(1);
    assertEquals("place=" + NIS + " city=" + NIS, weather(f));
    f.turn(1);
    assertEquals("place=" + OSLO + " city=" + OSLO, weather(f));
    f.turn(1);
    assertEquals("off, but the city stays", "place= city=" + OSLO, weather(f));
    f.turn(-1);
    assertEquals("place=" + OSLO + " city=" + OSLO, weather(f));
    f.turn(-1);
    assertEquals("place=" + NIS + " city=" + NIS, weather(f));
    f.turn(-1);
    assertEquals("place= city=" + NIS, weather(f));
  }

  @Test public void turnsWithFewOrStrangeCities() {
    Front none = with("", "");
    none.turn(1);
    none.turn(-1);
    assertEquals("place= city=", weather(none));
    Front gone = with("Gone|1|1", "Gone|1|1", NIS, OSLO);
    gone.turn(1);
    assertEquals("place=" + NIS + " city=" + NIS, weather(gone));
    gone = with("Gone|1|1", "Gone|1|1", NIS, OSLO);
    gone.turn(-1);
    assertEquals("place=" + OSLO + " city=" + OSLO, weather(gone));
  }

  @Test public void addsAndChooses() {
    Front f = with("", "");
    f.add(NIS, "Serbia; Europe");
    f.add(OSLO, "Norway");
    assertEquals("[" + NIS + ", " + OSLO + "] 'Serbia, Europe' 'Norway'", places(f));
    assertEquals("place=" + OSLO + " city=" + OSLO, weather(f));
    f.add(NIS, "again");
    assertEquals("not twice", 2, f.places.size());
    assertEquals("Serbia, Europe", f.where.get(0));
    assertEquals("place=" + NIS + " city=" + NIS, weather(f));
    f.add("A|1|1", "");
    f.add("B|1|1", "");
    assertEquals("the most is kept by the page, not here", 4, f.places.size());
  }

  /**
   * The country is lost: an empty line where= loads as one empty country, so the new one comes second and is cut
   * off.
   */
  @Test public void theFirstCityAfterAnySavedChoiceHasNoCountry() {
    assertTrue(save(new Front()));
    Front f = load();
    assertEquals("[] ''", places(f));
    f.add(NIS, "Serbia");
    assertEquals(Arrays.asList("", "Serbia"), f.where);
    assertTrue(save(f));
    assertEquals(Arrays.asList(""), load().where);
  }

  @Test public void removesTheCityThatShows() {
    Front f = with(OSLO, OSLO, NIS, OSLO, RENO);
    f.remove(1);
    assertEquals("[" + NIS + ", " + RENO + "] 'in N' 'in R'", places(f));
    assertEquals("the first one takes its place", "place=" + NIS + " city=" + NIS, weather(f));
    f.remove(0);
    assertEquals("place=" + RENO + " city=" + RENO, weather(f));
    f.remove(0);
    assertEquals("place= city=", weather(f));
    assertEquals("[] ", places(f));
  }

  @Test public void removesAnotherCityOrWhileOff() {
    Front f = with(OSLO, OSLO, NIS, OSLO);
    f.remove(0);
    assertEquals("place=" + OSLO + " city=" + OSLO, weather(f));
    f = with(OSLO, OSLO, NIS, OSLO, RENO);
    f.remove(2);
    assertEquals("place=" + OSLO + " city=" + OSLO, weather(f));
    f = with("", OSLO, NIS, OSLO);
    f.remove(1);
    assertEquals("stays off", "place= city=" + NIS, weather(f));
  }

  @Test public void nameOfAPlace() {
    assertEquals("Niš", Front.name(NIS));
    assertEquals("", Front.name(""));
    assertThrows(StringIndexOutOfBoundsException.class, () -> Front.name("Niš"));
  }

  // ---- what the helper says ----

  @Test public void givesUpOnlyOnThisChoice() {
    Front f = load("id=5", "view=on");
    assertFalse("nothing said", gaveUp(f));
    assertFalse(old(f));
    phone.helper("front", "on 5");
    assertFalse(gaveUp(f));
    assertFalse(old(f));
    phone.helper("front", "failed 5");
    assertTrue(gaveUp(f));
    assertFalse(old(f));
    phone.helper("front", "old 5");
    assertTrue(gaveUp(f));
    assertTrue(old(f));
    phone.helper("front", "failed 4");
    assertFalse(gaveUp(f));
    phone.helper("front", "old 55");
    assertFalse(gaveUp(f));
    assertFalse(old(f));
    phone.helper("front", "failed");
    assertFalse(gaveUp(f));
    assertEquals("failed", Front.done(phone.context()));
  }

  // ---- only apps with lights on ----

  @Test public void appsWithLights() throws Exception {
    assertEquals("apps=@missed @sms com.whatsapp", mine());
    prefs().putString("r:org.b", "1,0,0,0,0,1").putString("r:org.a", "1,0,0,0,0")
      .putString("r:org.off", "1,0,0,0,0,0").putString("r:org.dark", "0,0,0,0,0,1")
      .putString("r:@call", "1,0,0,0,0,1").putString("r:@low", "1,0,0,0,0,1")
      .putString("r:@call/Ann", "1,0,0,0,0,1").commit();
    assertEquals("apps=@missed @sms com.whatsapp org.a org.b", mine());
    prefs().putString("r:org.off/Ann", "1,0,0,0,0,1").putString("r:org.b/Bea", "1,0,0,0,0,1").commit();
    assertEquals("one person is enough", "apps=@missed @sms com.whatsapp org.a org.b org.off", mine());
    prefs().putBoolean("l:org.a", false).putBoolean("l:org.b", true).putBoolean("l:@sms", false).commit();
    assertEquals("not what is off the list", "apps=@missed com.whatsapp org.b org.off", mine());
  }

  @Test public void noAppsWithLights() throws Exception {
    prefs().putString("r:com.whatsapp", "8,1,1,1,1,0").putString("r:@sms", "0,1,1,1,1,1")
      .putBoolean("l:@missed", false).commit();
    assertEquals("apps=none", mine());
  }

  // ---- lights or quiet hours changed ----

  private void untouched(String... lines) throws Exception {
    stored(lines);
    changed();
    assertEquals(String.join("\n", lines) + "\n", stored());
  }

  private void savedAgain(String... lines) {
    stored(lines);
    changed();
    assertNotEquals("1", load().id);
  }

  @Test public void savesAgainOnlyWhenSomethingIsDifferent() throws Exception {
    untouched("id=1", "view=on", "apps=all", "quiet=23-7");
    untouched("id=1", "view=on", "apps=@missed @sms com.whatsapp", "quiet=23-7");
    savedAgain("id=1", "view=on", "apps=com.whatsapp", "quiet=23-7");
    assertEquals("@missed @sms com.whatsapp", load().apps);
    savedAgain("id=1", "view=on", "apps=all", "quiet=22-7");
    assertEquals("23-7", load().quiet);
    assertEquals("all", load().apps);
  }

  @Test public void doesNotSaveWhileOffOrGivenUp() throws Exception {
    untouched("id=1", "view=off", "apps=com.whatsapp", "quiet=");
    phone.helper("front", "failed 1");
    untouched("id=1", "view=on", "apps=com.whatsapp", "quiet=");
    phone.helper("front", "old 1");
    untouched("id=1", "view=on", "apps=com.whatsapp", "quiet=");
    phone.helper("front", "failed 0");
    savedAgain("id=1", "view=on", "apps=com.whatsapp", "quiet=");
    assertTrue(phone.file("front").delete());
    changed();
    assertFalse(phone.file("front").exists());
  }

  @Test public void followsTheRulesAndTheList() {
    String[] lines = {"id=1", "view=on", "apps=@missed @sms com.whatsapp", "quiet=23-7"};
    stored(lines);
    Rule red = new Rule();
    red.lamps = 1;
    red.save(phone.context(), "org.a/7");
    assertEquals("@missed @sms com.whatsapp org.a", load().apps);
    Rule.list(phone.context(), "@sms", false);
    assertEquals("@missed com.whatsapp org.a", load().apps);
    Rule.removePerson(phone.context(), "org.a/7");
    assertEquals("@missed com.whatsapp", load().apps);
  }

  // ---- the search for a city ----

  @Test public void readsCities() throws Exception {
    assertEquals("Niš|43.32|21.90 / Niš / Nišava, Serbia\nReno|39.53|-119.81|F / Reno / Nevada, United States",
      parse("{'results':[{'name':'Niš','latitude':43.32472,'longitude':21.90333,'feature_code':'PPLA',"
        + "'country_code':'RS','country':'Serbia','admin1':'Nišava'},"
        + "{'name':'Reno','latitude':39.52963,'longitude':-119.8138,'feature_code':'PPL',"
        + "'country_code':'US','country':'United States','admin1':'Nevada'}]}"));
  }

  private static String city(String more) {
    return "{'results':[{'name':'X','latitude':1,'longitude':2" + more + "}]}";
  }

  @Test public void readsCitiesWithLittleSaid() throws Exception {
    assertEquals("X|1.00|2.00 / X / ", parse(city("")));
    assertEquals("X|1.00|2.00 / X / Serbia", parse(city(",'country':'Serbia'")));
    assertEquals("the region has the same name", "X|1.00|2.00 / X / Serbia",
      parse(city(",'country':'Serbia','admin1':'X'")));
    assertEquals("X|1.00|2.00 / X / West, ", parse(city(",'admin1':'West'")));
  }

  @Test public void leavesOutWhatIsNoTown() throws Exception {
    assertEquals("", parse(city(",'feature_code':'AIRP'")));
    assertEquals("", parse(city(",'feature_code':''")));
    assertEquals("X|1.00|2.00 / X / ", parse(city(",'feature_code':'PPLX'")));
  }

  @Test public void fahrenheitWhereItIsUsual() throws Exception {
    for (String c : "US PR GU VI AS MP BS BZ KY PW FM MH LR".split(" "))
      assertEquals(c, "X|1.00|2.00|F / X / ", parse(city(",'country_code':'" + c + "'")));
    for (String c : new String[]{"GB", "CA", "us", ""})
      assertEquals(c, "X|1.00|2.00 / X / ", parse(city(",'country_code':'" + c + "'")));
  }

  @Test public void aNameCannotBreakTheFile() throws Exception {
    assertEquals("a b c d e f|1.00|2.00 / a b c d e f / ",
      parse("{\"results\":[{\"name\":\" a|b;c\\\"d\\\\e\\nf;\",\"latitude\":1,\"longitude\":2}]}"));
  }

  @Test public void numbersAreTheSameInEveryLanguage() throws Exception {
    Locale before = Locale.getDefault();
    try {
      for (String tag : new String[]{"de-DE", "ar-EG"}) {
        Locale.setDefault(Locale.forLanguageTag(tag));
        assertEquals("X|1.00|2.00 / X / ", parse(city("")));
      }
    } finally {
      Locale.setDefault(before);
    }
  }

  @Test public void answersWithoutCities() throws Exception {
    assertEquals("", parse("{}"));
    assertEquals("", parse("{'results':[]}"));
    assertEquals("", parse("{'results':'x'}"));
    for (String bad : new String[]{"", "<html>", "[]", "{'results':[1]}", "{'results':[{'name':'X'}]}",
      "{'results':[{'latitude':1,'longitude':2}]}"}) assertThrows(bad, JSONException.class, () -> parse(bad));
  }

  /** The build sends every request to a closed port. */
  @Test public void noInternetIsNotTheSameAsNoCities() {
    List<String[]> l = Front.cities("Niš & co");
    assertNull(l);
  }
}
