package app.callback.lights.helper;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * The small files the app and the helper on the Sailfish side talk through, one line each. What is chosen in
 * the app is in its files folder, where the helper watches for these names; what the helper reports is in the
 * folder "events" in there. Both sides have these names, so they cannot change here alone.
 */
public final class HelperFiles {
  // Chosen in the app.
  static final String CHOSEN_WIFI = "wifi-ipv6";
  static final String CHOSEN_BLUE_LIGHT = "blue-light";
  static final String CHOSEN_SOUND = "sound";
  static final String CHOSEN_KEYPAD_LIGHT = "keypad-light";
  static final String BATTERY_STATS_REQUEST = "battery-ask";
  /** Written by FrontSettings, as it has more than one line. */
  public static final String FRONT_SETTINGS = "front";
  public static final String FRONT_WEATHER_REQUEST = "show";

  // Reported by the helper: what it is and what it did.
  private static final String HELPER_VERSION = "helper";
  static final String DONE_WIFI = "wifi";
  static final String DONE_BLUE_LIGHT = "blue";
  static final String DONE_SOUND = "sound";
  static final String DONE_KEYPAD_LIGHT = "keypad-light";
  static final String KEYPAD_SWITCH = "keypad-switch";
  static final String SOUND_ROUTE = "route";
  static final String BLUETOOTH = "bluetooth";
  static final String BATTERY_STATS = "battery-stats";
  public static final String DONE_FRONT = "front";

  // Reported by the helper: what happens on the phone.
  static final String CALL = "call";
  static final String CALLER = "caller";
  static final String SENDER = "sender";
  static final String MISSED_CALL = "missed";
  static final String SMS = "sms";
  static final String LOCK = "lock";
  static final String CHARGER = "charger";
  static final String BATTERY = "battery";

  private final File chosen;
  private final File reported;

  public HelperFiles(Context context) {
    chosen = context.getFilesDir();
    reported = new File(chosen, "events");
  }

  public boolean isHelperInstalled() { return reportedFile(HELPER_VERSION).exists(); }

  /** The version of the helper; before 1.9.3 it only said "1". Empty without one. */
  public String helperVersion() { return reported(HELPER_VERSION); }

  // ---- chosen in the app ----

  public File chosenFile(String name) { return new File(chosen, name); }

  /** What was chosen last; empty if nothing was. */
  public String chosen(String name) { return firstLine(chosenFile(name)); }

  /** Says whether that worked. */
  public boolean choose(String name, String text) {
    try (FileWriter out = new FileWriter(chosenFile(name))) {
      out.write(text);
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  // ---- reported by the helper ----

  File reportedFile(String name) { return new File(reported, name); }

  /** What the helper said last; empty if it said nothing. */
  public String reported(String name) { return firstLine(reportedFile(name)); }

  /** The helper only reports into a folder that is there. */
  public void makeReportsFolder() { reported.mkdirs(); }

  String reportsPath() { return reported.getPath(); }

  static boolean isPhoneNumber(String name) { return name.equals(CALLER) || name.equals(SENDER); }

  /** Numbers that came while nobody was listening do not stay behind. */
  public void deletePhoneNumbers() {
    reportedFile(CALLER).delete();
    reportedFile(SENDER).delete();
  }

  /** The first line without spaces around it; empty if the file cannot be read. */
  static String firstLine(File file) {
    try (BufferedReader in = new BufferedReader(new FileReader(file))) {
      String line = in.readLine();
      return line == null ? "" : line.trim();
    } catch (IOException e) {
      return "";
    }
  }
}
