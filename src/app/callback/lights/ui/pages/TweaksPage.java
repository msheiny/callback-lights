package app.callback.lights.ui.pages;

import app.callback.lights.helper.Tweaks;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;

/** Settings on the Sailfish side of the phone, which the helper changes. */
public final class TweaksPage extends Page {
  private static final int KEYPAD_ROW = 0;
  private static final int SOUND_ROW = 1;
  private static final int WIFI_ROW = 2;
  private static final int BLUE_LIGHT_ROW = 3;

  private static final float OPTION_HEIGHT = 44;
  private static final float NOTE_TOP = 248;
  /** The keypad light and the sound can change without Lights. */
  private static final long REFRESH_MILLIS = 1000;

  public TweaksPage(Navigator navigator) { super(navigator); }

  private boolean hasHelper() { return session.helper.isHelperInstalled(); }

  @Override public String title() { return "Tweaks"; }

  @Override public boolean isWaitingForHelper() { return hasHelper() && session.tweaks.isWaiting(); }

  @Override public int rowCount() { return hasHelper() ? BLUE_LIGHT_ROW + 1 : 1; }

  @Override public void ok() {
    if (hasHelper()) turn(1);
    else openHelper();
  }

  @Override public void change(int step) {
    if (hasHelper()) turn(step);
  }

  @Override public void back() { navigator.open(new MenuPage(navigator, MenuPage.TWEAKS_ROW)); }

  private void openHelper() {
    navigator.open(new HelperPage(navigator, () -> navigator.open(new TweaksPage(navigator))));
  }

  /** The next (1) or previous (-1) choice on the selected row. */
  void turn(int step) {
    Tweaks tweaks = session.tweaks;
    switch (selected) {
      case KEYPAD_ROW:
        if (!tweaks.canDimKeypad()) return;
        int light = turned(tweaks.keypadLight(), step, Tweaks.KEYPAD_NAMES.length);
        navigator.afterSaving(tweaks.setKeypadLight(light));
        break;
      case SOUND_ROW:
        int sound = turned(tweaks.sound(), step, Tweaks.SOUND_NAMES.length);
        navigator.afterSaving(tweaks.setSound(sound));
        break;
      case WIFI_ROW:
        navigator.afterSaving(tweaks.setWifiIpv6(!tweaks.isWifiIpv6On()));
        break;
      default:
        navigator.afterSaving(tweaks.setBlueLight(!tweaks.isBlueLightOn()));
    }
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    if (!hasHelper()) {
      painter.note(80,
        "Tweaks need the helper, because",
        "they change settings on the Sailfish",
        "side of the phone.",
        "",
        "Press OK to install it.");
      onTapAnywhere(painter, this::openHelper);
      return;
    }
    Tweaks tweaks = session.tweaks;
    boolean canDim = tweaks.canDimKeypad();
    int keypadLight = tweaks.keypadLight();
    drawSetting(painter, KEYPAD_ROW, "Keypad light", canDim ? Tweaks.KEYPAD_NAMES[keypadLight] : "–");
    drawSetting(painter, SOUND_ROW, "Sound out", Tweaks.SOUND_NAMES[tweaks.sound()]);
    drawSetting(painter, WIFI_ROW, "IPv6 on Wi-Fi", tweaks.isWifiIpv6On() ? "On" : "Off");
    drawSetting(painter, BLUE_LIGHT_ROW, "Blue light", tweaks.isBlueLightOn() ? "On" : "Off");
    painter.note(NOTE_TOP, explanation(canDim, keypadLight));
    if (selected == KEYPAD_ROW || selected == SOUND_ROW) navigator.redrawAfter(REFRESH_MILLIS);
  }

  private void drawSetting(Painter painter, int row, String label, String value) {
    drawOption(painter, row, TOP + row * OPTION_HEIGHT, OPTION_HEIGHT, label, value);
  }

  private String[] explanation(boolean canDim, int keypadLight) {
    switch (selected) {
      case KEYPAD_ROW: return aboutKeypadLight(canDim, keypadLight);
      case SOUND_ROW: return aboutSound();
      case WIFI_ROW: return new String[]{
        "Some home routers wake the phone",
        "every few seconds over IPv6. Off",
        "saves battery then: on one phone",
        "standby went from 3.5 to 5 days.",
        "Wi-Fi still works, over IPv4.",
        "Mobile data is not changed."};
      default: return new String[]{
        "The phone's own blue light for chats.",
        "The helper turns it off, so it does",
        "not mix with your colours in Lights.",
        "On: the phone blinks blue as well.",
        "Blue is still yours to pick for",
        "any app in Notifications."};
    }
  }

  private String[] aboutKeypadLight(boolean canDim, int keypadLight) {
    if (!canDim) {
      return new String[]{
        "This needs the newest helper:",
        "choose Helper in the menu and press",
        "Update."};
    }
    if (session.tweaks.isKeypadOnlyOnOrOff()) {
      return new String[]{
        "This version of Sailfish OS lets the",
        "keys only be off or full."};
    }
    if (keypadLight == Tweaks.KEYPAD_OFF) {
      return new String[]{
        "The keys stay dark.",
        "",
        "Left, right: how bright they are."};
    }
    return new String[]{
      "How bright the keys are when they",
      "light up. The phone itself only",
      "knows on and off.",
      "",
      "When they light up is up to the phone:",
      "Settings, Keypad."};
  }

  private String[] aboutSound() {
    String route = session.tweaks.soundRoute();
    String now = route.isEmpty() ? "" : "Sound goes to: " + route;
    if (session.tweaks.sound() == Tweaks.SOUND_BLUETOOTH && session.tweaks.isBluetoothMissing()) {
      return new String[]{
        now,
        "",
        "No Bluetooth device ready for sound.",
        "Connect it in the phone's Bluetooth",
        "settings. If it is connected there,",
        "disconnect it and connect it again."};
    }
    return new String[]{
      now,
      "",
      "Stuck on the speaker, or on a",
      "Bluetooth device that is gone?",
      "Pick where it should go, then set",
      "it back to Auto."};
  }
}
