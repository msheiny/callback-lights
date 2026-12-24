package app.callback.lights.ui.pages;

import app.callback.lights.front.FrontSettings;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;

/** What the front screen shows, with a preview of it. */
final class FrontPage extends Page {
  private static final int ON_ROW = 0;
  private static final int SIGNAL_ROW = 1;
  private static final int APPS_ROW = 2;
  private static final int NAMES_ROW = 3;
  private static final int MESSAGE_ROW = 4;
  static final int WEATHER_ROW = 5;

  private static final float OPTIONS_TOP = 42;
  private static final float OPTION_HEIGHT = 37;
  private static final long HELPER_CHECK_MILLIS = 1000;

  private FrontPage(Navigator navigator, int row) {
    super(navigator);
    selected = row;
  }

  /** Opens the page with this row selected. Starts from what was saved last. */
  static void open(Navigator navigator, int row) {
    navigator.session.front = FrontSettings.load(navigator.context());
    navigator.open(new FrontPage(navigator, row));
  }

  /** Whether there is a helper that can do this. Without one the page says so and has no settings. */
  private boolean isSupported() { return session.frontStatus.isSupported(); }

  private boolean isGivenUp() { return session.frontStatus.isGivenUp(session.front); }

  /** Whether it shows, or will as soon as the helper has done it. */
  private boolean isOn() { return session.front.on && !isGivenUp(); }

  @Override public String title() { return "Front screen"; }

  @Override public String rightKey() { return "Help"; }

  @Override public boolean isWaitingForHelper() {
    return isSupported() && session.frontStatus.isWaiting(session.front);
  }

  @Override public boolean isChoosingWeather() { return selected == WEATHER_ROW; }

  @Override public int rowCount() { return isSupported() ? WEATHER_ROW + 1 : 1; }

  @Override public void action() { navigator.open(new GuidePage(navigator)); }

  @Override public void back() { navigator.open(new MenuPage(navigator, MenuPage.FRONT_ROW)); }

  @Override public void ok() {
    if (!isSupported()) openHelper();
    else if (selected == WEATHER_ROW) CitiesPage.open(navigator);
    else change(1);
  }

  private void openHelper() {
    navigator.open(new HelperPage(navigator, () -> open(navigator, ON_ROW)));
  }

  @Override public void change(int step) {
    if (!isSupported()) return;
    FrontSettings front = session.front;
    switch (selected) {
      case ON_ROW:
        front.on = !isOn(); // after it gave up, this tries again
        break;
      case SIGNAL_ROW:
        front.signalHidden = !front.signalHidden;
        break;
      case APPS_ROW:
        front.myAppsOnly = !front.myAppsOnly;
        break;
      case NAMES_ROW:
        front.namesHidden = !front.namesHidden;
        break;
      case MESSAGE_ROW:
        front.messagesDark = !front.messagesDark;
        break;
      default:
        if (front.city.isEmpty()) {
          CitiesPage.open(navigator);
          return;
        }
        front.turn(step);
    }
    navigator.afterSaving(front.save(navigator.context()));
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    if (isSupported()) drawSettings(painter);
    else drawUnsupported(painter);
  }

  private void drawUnsupported(Painter painter) {
    painter.note(76,
      "Clock, messages, calls, alarm, music",
      "and weather in retro dots, on the",
      "outer screen of the closed phone.",
      "");
    if (session.helper.isHelperInstalled()) {
      painter.note(168,
        "It needs the newest helper.",
        "Press OK to download it.");
    } else {
      painter.note(168,
        "It needs the helper, because that",
        "screen is on the Sailfish side.",
        "Press OK to install it.");
    }
    painter.frontPreview(252, "clock", "", true);
    onTapAnywhere(painter, this::openHelper);
    navigator.redrawAfter(HELPER_CHECK_MILLIS); // notices when it is there
  }

  private void drawSettings(Painter painter) {
    FrontSettings front = session.front;
    String city = FrontSettings.nameOf(front.place);
    boolean systemTooOld = session.frontStatus.needsNewerSystem(front);
    boolean givenUp = isGivenUp();
    boolean on = front.on && !givenUp;
    drawSetting(painter, ON_ROW, "Front screen", on ? "On" : "Off");
    drawSetting(painter, SIGNAL_ROW, "Signal, Wi-Fi", front.signalHidden ? "Hidden" : "Shown");
    drawSetting(painter, APPS_ROW, "Apps", front.myAppsOnly ? "My apps" : "All");
    drawSetting(painter, NAMES_ROW, "Names", front.namesHidden ? "Hidden" : "Shown");
    drawSetting(painter, MESSAGE_ROW, "New message", front.messagesDark ? "Stays dark" : "Lights up");
    drawSetting(painter, WEATHER_ROW, "Weather", city.isEmpty() ? "Off" : city);

    boolean aboutWeather = selected == WEATHER_ROW;
    boolean lit = on && (!aboutWeather || !city.isEmpty());
    painter.frontPreview(274, picture(), aboutWeather ? city : "", lit);
    painter.previewNote(289, explanation(systemTooOld, givenUp));
  }

  private void drawSetting(Painter painter, int row, String label, String value) {
    drawOption(painter, row, OPTIONS_TOP + row * OPTION_HEIGHT, OPTION_HEIGHT, label, value);
  }

  /** The preview that goes with the selected row; null for a dark screen. */
  private String picture() {
    FrontSettings front = session.front;
    String message = front.namesHidden ? "hidden" : "message";
    switch (selected) {
      case APPS_ROW: return front.myAppsOnly ? "message" : "news";
      case NAMES_ROW: return message;
      case MESSAGE_ROW: return front.messagesDark ? null : message;
      case WEATHER_ROW: return "weather";
      default: return front.signalHidden ? "plain" : "clock";
    }
  }

  private String[] explanation(boolean systemTooOld, boolean givenUp) {
    switch (selected) {
      case ON_ROW: return aboutFrontScreen(systemTooOld, givenUp);
      case SIGNAL_ROW: return aboutSignal();
      case APPS_ROW: return new String[]{
        "All: every app shows.",
        "My apps: only those with",
        "lights on in Notifications,",
        "so no news you don't need.",
        "Calls always show."};
      case NAMES_ROW: return new String[]{
        "Shown: who wrote.",
        "Hidden: only the app and",
        "how many, so nobody",
        "reads names from your",
        "closed phone."};
      case MESSAGE_ROW: return new String[]{
        "Lights up: the closed phone",
        "shows it for ten seconds, but",
        "not in quiet hours.",
        "Stays dark: you see it when",
        "you press a volume key."};
      default: return aboutWeather(session.front.on && !givenUp);
    }
  }

  private String[] aboutFrontScreen(boolean systemTooOld, boolean givenUp) {
    if (session.front.on && systemTooOld) {
      return new String[]{
        "Update Sailfish OS first:",
        "Settings, System, Sailfish",
        "OS updates. Yours is too old",
        "to show this. Then turn it",
        "on here again."};
    }
    if (givenUp) {
      return new String[]{
        "It turned itself off: the",
        "phone's home screen had",
        "trouble with it. Turn it on",
        "to try once more."};
    }
    if (session.front.on) {
      return new String[]{
        "Clock, messages, calls,",
        "alarm, music and charging",
        "are all on. Weather needs",
        "a city. Help shows them",
        "all, and what the keys do."};
    }
    return new String[]{
      "Clock, messages, calls,",
      "alarm, music, weather and",
      "charging in retro dots.",
      "Off: the phone's own screen.",
      "Help shows how it works."};
  }

  private String[] aboutSignal() {
    if (session.updates.isHelperBehindApp()) {
      return new String[]{
        "This needs the newest",
        "helper: choose Helper in",
        "the menu and press Update."};
    }
    return new String[]{
      "Shown: the mobile signal,",
      "LTE or 3G, and Wi-Fi above",
      "the clock.",
      "Hidden: only the date, time",
      "and battery."};
  }

  private String[] aboutWeather(boolean on) {
    if (session.front.places.isEmpty()) {
      return new String[]{
        "Press OK to pick your city.",
        "The forecast is from",
        "open-meteo.com, once an",
        "hour at most.",
        "Off: nothing is asked."};
    }
    if (FrontSettings.nameOf(session.front.place).isEmpty()) {
      return new String[]{
        "Off: nothing is asked.",
        "Left, right: your cities.",
        "OK: add or remove one."};
    }
    return new String[]{
      "Left, right: your cities, or",
      "Off. OK: add or remove one.",
      on ? "Close the phone now and" : "Turn on the front screen",
      on ? "this city shows first." : "above to see it there.",
      "From open-meteo.com."};
  }
}
