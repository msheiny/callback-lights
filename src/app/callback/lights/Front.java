package app.callback.lights;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/**
 * The front screen, as chosen here. It is drawn on the Sailfish side: the helper reads this file, hands the
 * choices to the phone's home screen and says in events/front what it has done.
 */
class Front {
  /** plain: the clock without the mobile signal and Wi-Fi. mine: only apps with lights on. dark: a new message does not light the closed phone. */
  boolean on, plain, mine, hidden, dark;
  /** Name|latitude|longitude, and |F where Fahrenheit is usual: the city that shows first. Without weather place is empty; city stays, to come back to. */
  String place = "", city = "", apps = "all", quiet = "", id = "";
  /** All cities, in the order they were added, and the country of each. Every one is a page of the front screen, so not many. */
  static final int MOST = 3;
  final List<String> places = new ArrayList<>(), where = new ArrayList<>();

  static File file(Context c) { return new File(c.getFilesDir(), "front"); }

  static Front load(Context c) {
    Front f = new Front();
    try (BufferedReader b = new BufferedReader(new FileReader(file(c)))) {
      for (String l; (l = b.readLine()) != null; ) {
        String v = l.substring(l.indexOf('=') + 1);
        switch (l.substring(0, Math.max(0, l.indexOf('=')))) {
          case "id": f.id = v; break;
          case "view": f.on = v.equals("on"); break;
          case "signal": f.plain = v.equals("hidden"); break;
          case "apps": f.apps = v; f.mine = !v.equals("all"); break;
          case "names": f.hidden = v.equals("hidden"); break;
          case "message": f.dark = v.equals("dark"); break;
          case "quiet": f.quiet = v; break;
          case "place": f.place = v; break;
          case "city": f.city = v; break;
          case "places": if (!v.isEmpty()) f.places.addAll(Arrays.asList(v.split(";"))); break;
          case "where": f.where.addAll(Arrays.asList(v.split(";", -1))); break;
        }
      }
    } catch (IOException e) { } // nothing chosen yet
    if (f.places.isEmpty() && !f.city.isEmpty()) f.places.add(f.city); // from before there could be more than one
    while (f.where.size() < f.places.size()) f.where.add("");
    return f;
  }

  /** In one move, as the helper may be reading it. */
  boolean save(Context c) {
    id = String.valueOf(System.currentTimeMillis());
    apps = mine ? mine(c) : "all";
    quiet = Rule.quiet(c);
    File f = new File(c.getFilesDir(), "front.new");
    try (FileWriter w = new FileWriter(f)) {
      w.write("id=" + id + "\nview=" + (on ? "on" : "off") + "\nsignal=" + (plain ? "hidden" : "shown") + "\napps=" + apps + "\nnames=" + (hidden ? "hidden" : "shown")
        + "\nmessage=" + (dark ? "dark" : "lights") + "\nquiet=" + quiet + "\nplace=" + place + "\ncity=" + city
        + "\nplaces=" + String.join(";", places) + "\nwhere=" + String.join(";", where.subList(0, places.size())) + "\n");
    } catch (IOException e) { return false; }
    return f.renameTo(file(c));
  }

  void choose(String p) { place = city = p; }

  /** Left and right on the Weather row: the cities one after another, then off. */
  void turn(int d) {
    int n = places.size() + 1, i = place.isEmpty() ? n - 1 : places.indexOf(place);
    i = (i + d + n) % n;
    if (i == n - 1) place = ""; else choose(places.get(i));
  }

  void add(String p, String country) {
    if (!places.contains(p)) { places.add(p); where.add(country.replace(';', ',')); }
    choose(p);
  }

  void remove(int i) {
    String p = places.remove(i); where.remove(i);
    if (!p.equals(city)) return;
    city = places.isEmpty() ? "" : places.get(0);
    if (!place.isEmpty()) place = city;
  }

  /** What the helper says: on, off or failed, and for which choice. Empty from a helper that is too old for this. */
  static String done(Context c) { return Events.read(new File(Events.dir(c), "front")); }

  /** Turned on here, but not there: the page did not come up, or (old) the phone's system is from before it could show one. */
  boolean gaveUp(Context c) { return done(c).equals("failed " + id) || old(c); }
  boolean old(Context c) { return done(c).equals("old " + id); }

  static String name(String place) { return place.isEmpty() ? "" : place.substring(0, place.indexOf('|')); }

  /** Apps with lights on, for anyone or for one person. Of the phone's own only SMS and missed calls are such; calls always show. */
  private static String mine(Context c) {
    Set<String> rules = new TreeSet<>(Arrays.asList("com.whatsapp", Events.MISSED, Events.SMS)), apps = new TreeSet<>();
    for (String k : Rule.prefs(c).getAll().keySet()) if (k.startsWith("r:")) rules.add(k.substring(2));
    for (String k : rules) {
      String app = Rule.app(k);
      if (app.startsWith("@") && !app.equals(Events.MISSED) && !app.equals(Events.SMS)) continue;
      if (!Boolean.FALSE.equals(Rule.listed(c, app)) && Rule.load(c, k).plays()) apps.add(app);
    }
    return apps.isEmpty() ? "none" : String.join(" ", apps);
  }

  /** Lights were turned on or off somewhere, or the quiet hours changed. */
  static void changed(Context c) {
    Front f = load(c);
    if (!f.on || f.gaveUp(c)) return; // put together anew when it is turned on
    if (f.mine && !f.apps.equals(mine(c)) || !f.quiet.equals(Rule.quiet(c))) f.save(c);
  }

  private static final List<String> FAHRENHEIT = Arrays.asList("US", "PR", "GU", "VI", "AS", "MP", "BS", "BZ", "KY", "PW", "FM", "MH", "LR");

  /** Cities that begin like this, from open-meteo.com as the forecast is: place, name, where it is. Null without internet. */
  static List<String[]> cities(String typed) {
    try {
      HttpURLConnection c = (HttpURLConnection) new URL("https://geocoding-api.open-meteo.com/v1/search?count=20&language=en&format=json&name=" + URLEncoder.encode(typed, "UTF-8")).openConnection();
      c.setConnectTimeout(15000); c.setReadTimeout(15000); c.setRequestProperty("User-Agent", "Lights");
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      try (InputStream in = c.getInputStream()) { byte[] b = new byte[8192]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
      finally { c.disconnect(); }
      return parseCities(o.toString("UTF-8"));
    } catch (IOException | JSONException e) { return null; }
  }

  /** The cities in an answer from open-meteo.com. */
  static List<String[]> parseCities(String json) throws JSONException {
    List<String[]> l = new ArrayList<>();
    JSONArray a = new JSONObject(json).optJSONArray("results");
    for (int i = 0; a != null && i < a.length(); i++) {
      JSONObject r = a.getJSONObject(i);
      if (!r.optString("feature_code", "PPL").startsWith("PPL")) continue; // an airport, a mountain
      String name = r.getString("name").replaceAll("[|;\"\\\\\\p{Cntrl}]", " ").trim(), region = r.optString("admin1"), country = r.optString("country");
      l.add(new String[]{String.format(Locale.US, "%s|%.2f|%.2f%s", name, r.getDouble("latitude"), r.getDouble("longitude"), FAHRENHEIT.contains(r.optString("country_code")) ? "|F" : ""),
        name, region.isEmpty() || region.equals(name) ? country : region + ", " + country});
    }
    return l;
  }
}
