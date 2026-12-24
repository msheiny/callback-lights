package app.callback.lights.helper;

import java.util.Arrays;
import java.util.List;

/**
 * Settings on the Sailfish side of the phone. The app writes what is chosen, the helper does it and reports
 * back. Each set method says whether the choice could be saved.
 */
public final class Tweaks {
  /** What can be chosen for the keypad light, as the helper knows it and as shown. */
  private static final List<String> KEYPAD = Arrays.asList("off", "2", "5", "10", "25", "50", "full");
  public static final String[] KEYPAD_NAMES = {"Off", "2 %", "5 %", "10 %", "25 %", "50 %", "Full"};
  public static final int KEYPAD_OFF = 0;
  private static final int KEYPAD_FULL = KEYPAD.size() - 1;

  /** Where sound can go, as the helper knows it and as shown. "auto" leaves it to the phone. */
  private static final List<String> SOUND = Arrays.asList("auto", "speaker", "bluetooth");
  public static final String[] SOUND_NAMES = {"Auto", "Speaker", "Bluetooth"};
  public static final int SOUND_BLUETOOTH = 2;

  private final HelperFiles files;

  public Tweaks(HelperFiles files) { this.files = files; }

  /** Whether the helper has yet to do something that was chosen here. */
  public boolean isWaiting() {
    return isWifiWaiting() || isBlueLightWaiting() || canDimKeypad() && isKeypadWaiting() || isSoundWaiting();
  }

  // ---- the light behind the number keys ----

  /** Only a helper that can dim that light says where the phone's own switch for it stands. */
  public boolean canDimKeypad() { return !keypadSwitch().isEmpty(); }

  private String keypadSwitch() { return files.reported(HelperFiles.KEYPAD_SWITCH); }

  /** "no" in front means that the phone's system knows no more than off and full. */
  private String keypadReport() { return files.reported(HelperFiles.DONE_KEYPAD_LIGHT); }

  public boolean isKeypadOnlyOnOrOff() { return keypadReport().startsWith("no"); }

  private boolean isKeypadWaiting() {
    return !keypadReport().endsWith(files.chosen(HelperFiles.CHOSEN_KEYPAD_LIGHT));
  }

  /** The index of the brightness. The phone's own switch, in its Settings, can turn it off or on as well. */
  public int keypadLight() {
    int chosen = KEYPAD.indexOf(files.chosen(HelperFiles.CHOSEN_KEYPAD_LIGHT).split(" ")[0]);
    if (isKeypadWaiting()) return Math.max(chosen, KEYPAD_OFF);
    if (keypadSwitch().equals("off")) return KEYPAD_OFF;
    return chosen > KEYPAD_OFF ? chosen : KEYPAD_FULL;
  }

  /** The time goes with it, so that the same choice again is a new one. */
  public boolean setKeypadLight(int index) {
    String choice = KEYPAD.get(index) + " " + System.currentTimeMillis() + "\n";
    return files.choose(HelperFiles.CHOSEN_KEYPAD_LIGHT, choice);
  }

  // ---- where sound goes ----

  /** The index of what is chosen; auto when nothing is. */
  public int sound() { return Math.max(SOUND.indexOf(files.chosen(HelperFiles.CHOSEN_SOUND)), 0); }

  public boolean setSound(int index) {
    return files.choose(HelperFiles.CHOSEN_SOUND, SOUND.get(index) + "\n");
  }

  private boolean isSoundWaiting() {
    boolean chosen = files.chosenFile(HelperFiles.CHOSEN_SOUND).exists();
    return chosen && !SOUND.get(sound()).equals(files.reported(HelperFiles.DONE_SOUND));
  }

  /** Where sound goes right now, in words; empty when the helper does not know. */
  public String soundRoute() {
    String route = files.reported(HelperFiles.SOUND_ROUTE);
    if (route.startsWith("bluetooth")) return "Bluetooth";
    if (route.startsWith("head")) return "Headphones"; // or a headset
    if (route.equals("speaker")) return "Speaker";
    if (route.equals("earpiece")) return "Earpiece";
    return route;
  }

  /** Whether no Bluetooth device is ready for sound. A helper before 1.9.9 does not say. */
  public boolean isBluetoothMissing() { return files.reported(HelperFiles.BLUETOOTH).equals("no"); }

  // ---- IPv6 on Wi-Fi ----

  /** "on", "off", or empty when never touched. */
  String chosenWifi() { return files.chosen(HelperFiles.CHOSEN_WIFI); }

  public boolean isWifiIpv6On() { return !chosenWifi().equals("off"); }

  public boolean setWifiIpv6(boolean on) { return files.choose(HelperFiles.CHOSEN_WIFI, onOrOff(on) + "\n"); }

  private boolean isWifiWaiting() {
    String chosen = chosenWifi();
    return !chosen.isEmpty() && !chosen.equals(files.reported(HelperFiles.DONE_WIFI));
  }

  // ---- the phone's own blue light for chats ----

  /** The helper turns this light off unless it is wanted here. */
  public boolean isBlueLightOn() { return files.chosen(HelperFiles.CHOSEN_BLUE_LIGHT).equals("on"); }

  public boolean setBlueLight(boolean on) {
    return files.choose(HelperFiles.CHOSEN_BLUE_LIGHT, onOrOff(on) + "\n");
  }

  private boolean isBlueLightWaiting() {
    boolean chosen = files.chosenFile(HelperFiles.CHOSEN_BLUE_LIGHT).exists();
    return chosen && !onOrOff(isBlueLightOn()).equals(files.reported(HelperFiles.DONE_BLUE_LIGHT));
  }

  private static String onOrOff(boolean on) { return on ? "on" : "off"; }
}
