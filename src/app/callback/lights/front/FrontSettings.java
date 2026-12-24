package app.callback.lights.front;

import android.content.Context;
import app.callback.lights.helper.HelperFiles;
import app.callback.lights.rules.QuietHours;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The front screen, as chosen here: one "name=value" per line in a file. It is drawn on the Sailfish side:
 * the helper reads the file, hands the choices to the phone's home screen and says what came of it, which is
 * in {@link FrontStatus}.
 *
 * <p>A place is written "Name|latitude|longitude", with "|F" after it where Fahrenheit is usual.
 */
public final class FrontSettings {
  /** Every city is a page of the front screen, so not many. */
  public static final int MOST_PLACES = 3;

  private static final String ALL_APPS = "all";
  private static final String TEMPORARY_FILE = "front.new";
  private static final String SEPARATOR = ";";

  public boolean on;
  /** The clock is without the mobile signal and Wi-Fi. */
  public boolean signalHidden;
  /** Only apps with lights on show, instead of all. */
  public boolean myAppsOnly;
  /** Who wrote is not shown. */
  public boolean namesHidden;
  /** A new message does not light the closed phone. */
  public boolean messagesDark;

  /** The place that shows first; empty when the weather is off. */
  public String place = "";
  /** The place to come back to when the weather is turned on again. */
  public String city = "";
  /** All places, in the order they were added. */
  public final List<String> places = new ArrayList<>();
  /** The country of each place, and maybe the region. */
  public final List<String> countries = new ArrayList<>();

  /** The apps to show, as last saved: ALL_APPS or what {@link AppFilter} found. */
  String apps = ALL_APPS;
  /** The quiet hours, as last saved. */
  String quietHours = "";
  /** Different after each save. The helper repeats it to say which choice it is talking about. */
  String id = "";

  // ---- the file ----

  static File file(Context context) {
    return new HelperFiles(context).chosenFile(HelperFiles.FRONT_SETTINGS);
  }

  /** What was saved last, or the usual choices. */
  public static FrontSettings load(Context context) {
    FrontSettings settings = new FrontSettings();
    try (BufferedReader in = new BufferedReader(new FileReader(file(context)))) {
      for (String line = in.readLine(); line != null; line = in.readLine()) {
        int equals = line.indexOf('=');
        if (equals >= 0) settings.set(line.substring(0, equals), line.substring(equals + 1));
      }
    } catch (IOException e) {
      // Nothing was chosen yet.
    }
    // A file from an old version has one city and no places.
    if (settings.places.isEmpty() && !settings.city.isEmpty()) settings.places.add(settings.city);
    while (settings.countries.size() < settings.places.size()) settings.countries.add("");
    return settings;
  }

  private void set(String name, String value) {
    switch (name) {
      case "id":
        id = value;
        break;
      case "view":
        on = value.equals("on");
        break;
      case "signal":
        signalHidden = value.equals("hidden");
        break;
      case "apps":
        apps = value;
        myAppsOnly = !value.equals(ALL_APPS);
        break;
      case "names":
        namesHidden = value.equals("hidden");
        break;
      case "message":
        messagesDark = value.equals("dark");
        break;
      case "quiet":
        quietHours = value;
        break;
      case "place":
        place = value;
        break;
      case "city":
        city = value;
        break;
      case "places":
        if (!value.isEmpty()) places.addAll(Arrays.asList(value.split(SEPARATOR)));
        break;
      case "where":
        countries.addAll(Arrays.asList(value.split(SEPARATOR, -1)));
        break;
      default: // from another version
    }
  }

  /** Saves in one move, as the helper may be reading the file. Says whether that worked. */
  public boolean save(Context context) {
    id = String.valueOf(System.currentTimeMillis());
    apps = myAppsOnly ? AppFilter.appsWithLights(context) : ALL_APPS;
    quietHours = new QuietHours(context).format();
    File temporary = new File(context.getFilesDir(), TEMPORARY_FILE);
    try (FileWriter out = new FileWriter(temporary)) {
      out.write(format());
    } catch (IOException e) {
      return false;
    }
    return temporary.renameTo(file(context));
  }

  private String format() {
    return "id=" + id
      + "\nview=" + (on ? "on" : "off")
      + "\nsignal=" + (signalHidden ? "hidden" : "shown")
      + "\napps=" + apps
      + "\nnames=" + (namesHidden ? "hidden" : "shown")
      + "\nmessage=" + (messagesDark ? "dark" : "lights")
      + "\nquiet=" + quietHours
      + "\nplace=" + place
      + "\ncity=" + city
      + "\nplaces=" + String.join(SEPARATOR, places)
      + "\nwhere=" + String.join(SEPARATOR, countries.subList(0, places.size()))
      + "\n";
  }

  /**
   * Lights were turned on or off somewhere, or the quiet hours changed: saves again if that makes a difference
   * to the front screen. While it is off that can wait, as turning it on saves anyway.
   */
  public static void refresh(Context context) {
    FrontSettings settings = load(context);
    if (!settings.on || new FrontStatus(context).isGivenUp(settings)) return;
    boolean appsDiffer = settings.myAppsOnly && !settings.apps.equals(AppFilter.appsWithLights(context));
    boolean quietHoursDiffer = !settings.quietHours.equals(new QuietHours(context).format());
    if (appsDiffer || quietHoursDiffer) settings.save(context);
  }

  // ---- places ----

  /** The name in a place; empty without one. */
  public static String nameOf(String place) {
    return place.isEmpty() ? "" : place.substring(0, place.indexOf('|'));
  }

  /** Lets this place show first. */
  public void choose(String place) {
    this.place = place;
    city = place;
  }

  /** To the next (1) or previous (-1) choice of weather: the places one after another, then off. */
  public void turn(int step) {
    int off = places.size();
    int choices = places.size() + 1;
    int current = place.isEmpty() ? off : places.indexOf(place);
    int next = (current + step + choices) % choices;
    if (next == off) place = "";
    else choose(places.get(next));
  }

  /** Adds a place unless it is there already, and chooses it. */
  public void add(String place, String country) {
    if (!places.contains(place)) {
      places.add(place);
      countries.add(country.replace(SEPARATOR, ","));
    }
    choose(place);
  }

  /** Removes a place. If it was the chosen one, the first of the others takes over. */
  public void remove(int index) {
    String removed = places.remove(index);
    countries.remove(index);
    if (!removed.equals(city)) return;
    city = places.isEmpty() ? "" : places.get(0);
    if (!place.isEmpty()) place = city;
  }
}
